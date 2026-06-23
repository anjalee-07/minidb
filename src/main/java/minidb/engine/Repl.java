package minidb.engine;

import minidb.execution.ResultSet;
import minidb.storage.Column;
import minidb.storage.Values;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/** A simple interactive SQL shell. Type statements terminated by ';'. */
public class Repl {
    public static void main(String[] args) throws Exception {
        Path dataDir = Paths.get(args.length > 0 ? args[0] : "data");
        Engine engine = new Engine(dataDir);
        System.out.println("MiniDB — a tiny SQL engine. Data dir: " + dataDir.toAbsolutePath());
        System.out.println("Type SQL ending with ';'. Commands: \\tables, \\demo, \\quit\n");

        // auto-run the demo script if present
        autoload(engine);

        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        StringBuilder buffer = new StringBuilder();
        System.out.print("minidb> ");
        String line;
        while ((line = in.readLine()) != null) {
            String trimmed = line.trim();
            if (trimmed.equals("\\quit") || trimmed.equals("\\q") || trimmed.equalsIgnoreCase("exit")) break;
            if (trimmed.equals("\\tables")) { printTables(engine); System.out.print("minidb> "); continue; }
            buffer.append(line).append('\n');
            if (line.contains(";")) {
                for (String sql : buffer.toString().split(";")) {
                    if (sql.trim().isEmpty()) continue;
                    runOne(engine, sql.trim());
                }
                buffer.setLength(0);
                System.out.print("minidb> ");
            }
        }
        System.out.println("bye.");
    }

    private static void autoload(Engine engine) {
        try {
            engine.execute("LOAD 'employees.csv' AS employees");
            engine.execute("LOAD 'departments.csv' AS departments");
            System.out.println("(auto-loaded employees + departments)\n");
        } catch (Exception ignored) {
            // demo data not present; that's fine
        }
    }

    private static void runOne(Engine engine, String sql) {
        try {
            long t0 = System.nanoTime();
            Result r = engine.execute(sql);
            double ms = (System.nanoTime() - t0) / 1_000_000.0;
            switch (r.kind) {
                case MESSAGE:
                    System.out.println(r.message);
                    break;
                case EXPLAIN:
                    System.out.println(r.message);
                    break;
                case SELECT:
                    printResult(r.resultSet);
                    System.out.printf("(%d rows, %.2fms)%n", r.resultSet.rowCount(), ms);
                    break;
            }
        } catch (Exception e) {
            System.out.println("ERROR: " + e.getMessage());
        }
        System.out.println();
    }

    private static void printResult(ResultSet rs) {
        List<String> headers = new ArrayList<>();
        for (Column c : rs.columns) headers.add(c.name);
        int n = headers.size();
        int[] width = new int[n];
        for (int i = 0; i < n; i++) width[i] = headers.get(i).length();
        List<String[]> cells = new ArrayList<>();
        int limit = Math.min(rs.rows.size(), 50);
        for (int r = 0; r < limit; r++) {
            String[] row = new String[n];
            for (int i = 0; i < n; i++) {
                row[i] = Values.display(rs.rows.get(r)[i]);
                width[i] = Math.max(width[i], row[i].length());
            }
            cells.add(row);
        }
        printRow(headers.toArray(new String[0]), width);
        printSeparator(width);
        for (String[] row : cells) printRow(row, width);
        if (rs.rows.size() > limit) {
            System.out.println("... (" + (rs.rows.size() - limit) + " more rows)");
        }
    }

    private static void printRow(String[] cells, int[] width) {
        StringBuilder sb = new StringBuilder("| ");
        for (int i = 0; i < cells.length; i++) {
            sb.append(pad(cells[i], width[i])).append(" | ");
        }
        System.out.println(sb.toString().stripTrailing());
    }

    private static void printSeparator(int[] width) {
        StringBuilder sb = new StringBuilder("|");
        for (int w : width) sb.append("-".repeat(w + 2)).append("|");
        System.out.println(sb);
    }

    private static String pad(String s, int w) {
        if (s.length() >= w) return s;
        return s + " ".repeat(w - s.length());
    }

    private static void printTables(Engine engine) {
        engine.database().all().forEach((name, table) -> {
            StringBuilder sb = new StringBuilder();
            for (Column c : table.columns) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(c.name).append(' ').append(c.type);
            }
            System.out.printf("%s (%d rows): %s%n", name, table.rowCount(), sb);
        });
    }
}
