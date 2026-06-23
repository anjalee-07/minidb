package minidb.execution;

import minidb.parser.ast.Statement;
import minidb.storage.Column;
import minidb.storage.Values;

import java.util.ArrayList;
import java.util.List;

/** In-memory sort: buffers all child rows, then orders them by the ORDER BY keys. */
public class SortOp implements Operator {
    private final Operator child;
    private final List<Statement.OrderItem> keys;
    private List<Object[]> buffer;
    private int pos;

    public SortOp(Operator child, List<Statement.OrderItem> keys) {
        this.child = child;
        this.keys = keys;
    }

    @Override
    public void open() {
        child.open();
        buffer = new ArrayList<>();
        Object[] row;
        while ((row = child.next()) != null) buffer.add(row);
        child.close();
        List<Column> schema = child.schema();
        buffer.sort((a, b) -> {
            for (Statement.OrderItem k : keys) {
                Object va = Evaluator.eval(k.expr, a, schema);
                Object vb = Evaluator.eval(k.expr, b, schema);
                int cmp = Values.compare(va, vb);
                if (cmp != 0) return k.ascending ? cmp : -cmp;
            }
            return 0;
        });
        pos = 0;
    }

    @Override
    public Object[] next() {
        if (pos >= buffer.size()) return null;
        return buffer.get(pos++);
    }

    @Override public void close() {}

    @Override public List<Column> schema() { return child.schema(); }
}
