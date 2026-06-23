package minidb.execution;

import minidb.storage.Column;

import java.util.List;

/** A materialized query result: column metadata plus the rows. */
public class ResultSet {
    public final List<Column> columns;
    public final List<Object[]> rows;
    public double elapsedMs;

    public ResultSet(List<Column> columns, List<Object[]> rows) {
        this.columns = columns;
        this.rows = rows;
    }

    public int rowCount() {
        return rows.size();
    }
}
