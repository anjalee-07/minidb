package minidb.execution;

import minidb.storage.Column;

import java.util.List;

/** Emits at most {@code count} rows, then stops pulling from its child. */
public class LimitOp implements Operator {
    private final Operator child;
    private final int count;
    private int emitted;

    public LimitOp(Operator child, int count) {
        this.child = child;
        this.count = count;
    }

    @Override public void open() { child.open(); emitted = 0; }

    @Override
    public Object[] next() {
        if (emitted >= count) return null;
        Object[] row = child.next();
        if (row == null) return null;
        emitted++;
        return row;
    }

    @Override public void close() { child.close(); }

    @Override public List<Column> schema() { return child.schema(); }
}
