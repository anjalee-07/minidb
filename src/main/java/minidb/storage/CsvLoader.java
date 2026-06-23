package minidb.storage;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads a CSV file into a {@link Table}, auto-detecting column types from the data.
 * Supports quoted fields with embedded commas and escaped quotes ("").
 */
public final class CsvLoader {
    private CsvLoader() {}

    public static Table load(String tableName, Path path) throws IOException {
        try (BufferedReader br = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String headerLine = br.readLine();
            if (headerLine == null) {
                throw new IOException("Empty CSV file: " + path);
            }
            List<String> headers = parseLine(headerLine);
            int n = headers.size();
            DataType[] types = new DataType[n];
            for (int i = 0; i < n; i++) types[i] = DataType.NULL;

            List<String[]> raw = new ArrayList<>();
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isEmpty()) continue;
                List<String> cells = parseLine(line);
                String[] arr = new String[n];
                for (int i = 0; i < n; i++) {
                    arr[i] = i < cells.size() ? cells.get(i) : null;
                    types[i] = Values.merge(types[i], Values.inferCell(arr[i]));
                }
                raw.add(arr);
            }
            // Any column that stayed NULL (e.g. all-empty) defaults to VARCHAR.
            List<Column> columns = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                DataType t = types[i] == DataType.NULL ? DataType.VARCHAR : types[i];
                columns.add(new Column(tableName, headers.get(i).trim(), t));
            }
            Table table = new Table(tableName, columns);
            for (String[] arr : raw) {
                Object[] row = new Object[n];
                for (int i = 0; i < n; i++) {
                    row[i] = Values.parse(arr[i], columns.get(i).type);
                }
                table.addRow(row);
            }
            return table;
        }
    }

    /** Minimal RFC-4180-ish CSV line parser. */
    static List<String> parseLine(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        sb.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    sb.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                out.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(c);
            }
        }
        out.add(sb.toString());
        return out;
    }
}
