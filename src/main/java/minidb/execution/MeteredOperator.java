package minidb.execution;

import minidb.planner.Plan;
import minidb.storage.Column;

import java.util.List;

/** Wraps an operator to record row counts and elapsed time back onto its plan node. */
public class MeteredOperator implements Operator {
    private final Operator inner;
    private final Plan node;
    private long rows;
    private long nanos;

    public MeteredOperator(Operator inner, Plan node) {
        this.inner = inner;
        this.node = node;
    }

    @Override
    public void open() {
        long t0 = System.nanoTime();
        inner.open();
        nanos += System.nanoTime() - t0;
        rows = 0;
    }

    @Override
    public Object[] next() {
        long t0 = System.nanoTime();
        Object[] r = inner.next();
        nanos += System.nanoTime() - t0;
        if (r != null) rows++;
        else publish();
        return r;
    }

    @Override
    public void close() {
        inner.close();
        publish();
    }

    private void publish() {
        node.actualRows = rows;
        node.actualMs = nanos / 1_000_000.0;
    }

    @Override public List<Column> schema() { return inner.schema(); }
}
