package minidb.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import minidb.engine.Benchmark;
import minidb.engine.Engine;
import minidb.engine.Result;
import minidb.execution.ResultSet;
import minidb.planner.Plan;
import minidb.storage.Column;
import minidb.storage.Table;
import minidb.storage.Values;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * A dependency-free HTTP API exposing the engine to the React frontend.
 *   POST /api/query     {"sql": "..."}  -> result set / message / explain
 *   GET  /api/tables                     -> loaded tables + schema
 *   GET  /api/benchmark                  -> index vs table-scan timings
 */
public class ApiServer {
    private final Engine engine;
    private final int port;
    private final Path webDir;

    public ApiServer(Engine engine, int port, Path webDir) {
        this.engine = engine;
        this.port = port;
        this.webDir = webDir;
    }

    public void start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/query", this::handleQuery);
        server.createContext("/api/tables", this::handleTables);
        server.createContext("/api/benchmark", this::handleBenchmark);
        server.createContext("/", this::handleStatic);
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
        System.out.println("MiniDB API listening on http://localhost:" + port);
        System.out.println("  POST /api/query  GET /api/tables  GET /api/benchmark");
    }

    // ---------------- handlers ----------------
    private void handleQuery(HttpExchange ex) throws IOException {
        if (cors(ex)) return;
        try {
            String body = readBody(ex);
            String sql = extractStringField(body, "sql");
            if (sql == null || sql.isBlank()) {
                send(ex, 400, "{\"error\":\"missing sql\"}");
                return;
            }
            Result r = engine.execute(sql);
            send(ex, 200, resultToJson(r));
        } catch (Exception e) {
            send(ex, 200, "{\"kind\":\"error\",\"error\":" + Json.quote(String.valueOf(e.getMessage())) + "}");
        }
    }

    private void handleTables(HttpExchange ex) throws IOException {
        if (cors(ex)) return;
        StringBuilder sb = new StringBuilder("{\"tables\":[");
        boolean first = true;
        for (Map.Entry<String, Table> e : engine.database().all().entrySet()) {
            if (!first) sb.append(',');
            first = false;
            Table t = e.getValue();
            sb.append("{\"name\":").append(Json.quote(t.name))
              .append(",\"rows\":").append(t.rowCount())
              .append(",\"indexes\":").append(t.indexes.size())
              .append(",\"columns\":[");
            for (int i = 0; i < t.columns.size(); i++) {
                Column c = t.columns.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"name\":").append(Json.quote(c.name))
                  .append(",\"type\":").append(Json.quote(c.type.name()))
                  .append(",\"indexed\":").append(t.hasIndex(c.name)).append('}');
            }
            sb.append("]}");
        }
        sb.append("]}");
        send(ex, 200, sb.toString());
    }

    private void handleBenchmark(HttpExchange ex) throws IOException {
        if (cors(ex)) return;
        try {
            // smaller default sizes keep the HTTP request snappy; override via ?sizes=
            int[] sizes = parseSizes(ex.getRequestURI().getQuery());
            List<Benchmark.Point> points = new Benchmark().run(sizes, 3);
            StringBuilder sb = new StringBuilder("{\"points\":[");
            for (int i = 0; i < points.size(); i++) {
                Benchmark.Point p = points.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"rows\":").append(p.rows)
                  .append(",\"tableScanMs\":").append(round(p.tableScanMs))
                  .append(",\"indexScanMs\":").append(round(p.indexScanMs))
                  .append(",\"speedup\":").append(round(p.speedup)).append('}');
            }
            sb.append("]}");
            send(ex, 200, sb.toString());
        } catch (Exception e) {
            send(ex, 200, "{\"error\":" + Json.quote(String.valueOf(e.getMessage())) + "}");
        }
    }

    private void handleStatic(HttpExchange ex) throws IOException {
        if (cors(ex)) return;
        if (webDir == null) {
            send(ex, 404, "Frontend not built. Run the Vite dev server or build it into web/.");
            return;
        }
        String path = ex.getRequestURI().getPath();
        if (path.equals("/")) path = "/index.html";
        Path file = webDir.resolve(path.substring(1)).normalize();
        if (!file.startsWith(webDir) || !Files.exists(file) || Files.isDirectory(file)) {
            file = webDir.resolve("index.html"); // SPA fallback
        }
        if (!Files.exists(file)) {
            send(ex, 404, "not found");
            return;
        }
        byte[] bytes = Files.readAllBytes(file);
        ex.getResponseHeaders().set("Content-Type", contentType(file.toString()));
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    // ---------------- serialization ----------------
    private String resultToJson(Result r) {
        switch (r.kind) {
            case MESSAGE:
                return "{\"kind\":\"message\",\"message\":" + Json.quote(r.message) + "}";
            case EXPLAIN:
                return "{\"kind\":\"explain\",\"text\":" + Json.quote(r.message)
                        + ",\"plan\":" + planToJson(r.plan) + "}";
            case SELECT:
            default:
                return selectToJson(r.resultSet, r.plan);
        }
    }

    private String selectToJson(ResultSet rs, Plan plan) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"kind\":\"result\",\"columns\":[");
        for (int i = 0; i < rs.columns.size(); i++) {
            Column c = rs.columns.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"name\":").append(Json.quote(c.name))
              .append(",\"type\":").append(Json.quote(c.type.name())).append('}');
        }
        sb.append("],\"rows\":[");
        int max = Math.min(rs.rows.size(), 1000); // cap payload
        for (int r = 0; r < max; r++) {
            if (r > 0) sb.append(',');
            Object[] row = rs.rows.get(r);
            sb.append('[');
            for (int i = 0; i < row.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(cellJson(row[i]));
            }
            sb.append(']');
        }
        sb.append("],\"rowCount\":").append(rs.rowCount())
          .append(",\"truncated\":").append(rs.rows.size() > max)
          .append(",\"elapsedMs\":").append(round(rs.elapsedMs))
          .append(",\"plan\":").append(planToJson(plan)).append('}');
        return sb.toString();
    }

    private String cellJson(Object v) {
        if (v == null) return "null";
        if (v instanceof Number || v instanceof Boolean) return Json.value(v);
        return Json.quote(Values.display(v));
    }

    private String planToJson(Plan node) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"label\":").append(Json.quote(node.label()));
        sb.append(",\"rows\":").append(node.actualRows);
        sb.append(",\"ms\":").append(round(Math.max(node.actualMs, 0)));
        sb.append(",\"details\":{");
        Map<String, String> d = node.details();
        boolean first = true;
        for (Map.Entry<String, String> e : d.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            sb.append(Json.quote(e.getKey())).append(':').append(Json.quote(e.getValue()));
        }
        sb.append("},\"children\":[");
        for (int i = 0; i < node.children.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(planToJson(node.children.get(i)));
        }
        sb.append("]}");
        return sb.toString();
    }

    // ---------------- http helpers ----------------
    private boolean cors(HttpExchange ex) throws IOException {
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
        if (ex.getRequestMethod().equalsIgnoreCase("OPTIONS")) {
            ex.sendResponseHeaders(204, -1);
            ex.close();
            return true;
        }
        return false;
    }

    private void send(HttpExchange ex, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        if (!ex.getResponseHeaders().containsKey("Content-Type")) {
            ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        }
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private String readBody(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Minimal extractor for a top-level JSON string field. */
    static String extractStringField(String json, String field) {
        String needle = "\"" + field + "\"";
        int k = json.indexOf(needle);
        if (k < 0) return null;
        int i = json.indexOf(':', k + needle.length());
        if (i < 0) return null;
        i++;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
        if (i >= json.length() || json.charAt(i) != '"') return null;
        i++;
        StringBuilder sb = new StringBuilder();
        while (i < json.length()) {
            char c = json.charAt(i++);
            if (c == '\\' && i < json.length()) {
                char n = json.charAt(i++);
                switch (n) {
                    case 'n': sb.append('\n'); break;
                    case 't': sb.append('\t'); break;
                    case 'r': sb.append('\r'); break;
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    default: sb.append(n);
                }
            } else if (c == '"') {
                return sb.toString();
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private int[] parseSizes(String query) {
        if (query != null && query.startsWith("sizes=")) {
            String[] parts = query.substring("sizes=".length()).split(",");
            int[] out = new int[parts.length];
            for (int i = 0; i < parts.length; i++) out[i] = Integer.parseInt(parts[i].trim());
            return out;
        }
        return new int[]{10_000, 50_000, 100_000, 200_000};
    }

    private static double round(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    private String contentType(String name) {
        if (name.endsWith(".html")) return "text/html; charset=utf-8";
        if (name.endsWith(".js")) return "text/javascript; charset=utf-8";
        if (name.endsWith(".css")) return "text/css; charset=utf-8";
        if (name.endsWith(".json")) return "application/json";
        if (name.endsWith(".svg")) return "image/svg+xml";
        return "application/octet-stream";
    }

    // ---------------- entry point ----------------
    public static void main(String[] args) throws Exception {
        Path dataDir = Paths.get(System.getProperty("minidb.data", "data"));
        int port = Integer.parseInt(System.getProperty("minidb.port", "8080"));
        String web = System.getProperty("minidb.web", "web");
        Path webDir = Paths.get(web);
        Engine engine = new Engine(dataDir);
        // auto-load demo data + an index so the UI has something to show immediately
        try {
            engine.execute("LOAD 'employees.csv' AS employees");
            engine.execute("LOAD 'departments.csv' AS departments");
            engine.execute("CREATE INDEX idx_dept ON employees(dept_id)");
            System.out.println("Demo data loaded (employees, departments) + idx_dept.");
        } catch (Exception e) {
            System.out.println("Demo data not loaded: " + e.getMessage());
        }
        new ApiServer(engine, port, Files.exists(webDir) ? webDir : null).start();
    }
}
