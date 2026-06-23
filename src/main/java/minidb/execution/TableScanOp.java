package minidb.execution;

import minidb.storage.Column;
import minidb.storage.Table;

import java.util.ArrayList;
import java.util.List;

/** Full table scan: streams every row of a table in storage order. */
public class TableScanOp implements Operator {
    private final Table table;
    private final List<Column> schema;
    private int pos;

    public TableScanOp(Table table, String alias) {
        this.table = table;
        this.schema = new ArrayList<>(table.columns.size());
        for (Column c : table.columns) {
            schema.add(new Column(alias, c.name, c.type));
        }
    }

    @Override public void open() { pos = 0; }

    @Override
    public Object[] next() {
        if (pos >= table.rows.size()) return null;
        return table.rows.get(pos++);
    }

    @Override public void close() {}

    @Override public List<Column> schema() { return schema; }
}
