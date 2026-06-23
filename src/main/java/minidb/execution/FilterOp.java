package minidb.execution;

import minidb.parser.ast.Expr;
import minidb.storage.Column;

import java.util.List;

/** Passes through only the rows for which a predicate evaluates true. */
public class FilterOp implements Operator {
    private final Operator child;
    private final Expr predicate;

    public FilterOp(Operator child, Expr predicate) {
        this.child = child;
        this.predicate = predicate;
    }

    @Override public void open() { child.open(); }

    @Override
    public Object[] next() {
        Object[] row;
        while ((row = child.next()) != null) {
            if (Evaluator.truthy(Evaluator.eval(predicate, row, child.schema()))) {
                return row;
            }
        }
        return null;
    }

    @Override public void close() { child.close(); }

    @Override public List<Column> schema() { return child.schema(); }
}
