package minidb.storage;

import minidb.index.Index;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An in-memory table: a schema (ordered columns) plus a list of rows.
 * Rows are {@code Object[]} where each slot holds a Long (INT), Double (FLOAT),
 * Boolean (BOOLEAN), String (VARCHAR) or {@code null} (NULL).
 */
public class Table {
    public final String name;
    public final List<Column> columns;
    public final List<Object[]> rows;
    /** Indexes keyed by the column name they cover. */
    public final Map<String, Index> indexes = new HashMap<>();

    public Table(String name, List<Column> columns) {
        this.name = name;
        this.columns = columns;
        this.rows = new ArrayList<>();
    }

    public Table(String name, List<Column> columns, List<Object[]> rows) {
        this.name = name;
        this.columns = columns;
        this.rows = rows;
    }

    public int columnIndex(String columnName) {
        for (int i = 0; i < columns.size(); i++) {
            if (columns.get(i).name.equalsIgnoreCase(columnName)) {
                return i;
            }
        }
        return -1;
    }

    public int rowCount() {
        return rows.size();
    }

    public void addRow(Object[] row) {
        rows.add(row);
    }

    public boolean hasIndex(String columnName) {
        return indexes.containsKey(columnName.toLowerCase());
    }

    public Index getIndex(String columnName) {
        return indexes.get(columnName.toLowerCase());
    }

    public void addIndex(String columnName, Index index) {
        indexes.put(columnName.toLowerCase(), index);
    }
}
