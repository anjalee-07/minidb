package minidb.execution;

import minidb.parser.ast.Expr;
import minidb.parser.ast.Statement;
import minidb.storage.Column;

import java.util.ArrayList;
import java.util.List;

/** Classic nested-loop join. Materializes the right side, then scans it per left row. */
public class NestedLoopJoinOp implements Operator {
    private final Operator left;
    private final Operator right;
    private final Expr condition;
    private final Statement.Join.Kind kind;
    private final List<Column> schema;
    private final int leftWidth;
    private final int rightWidth;

    private List<Object[]> rightRows;
    private Object[] currentLeft;
    private int rightIdx;
    private boolean matchedCurrent;

    public NestedLoopJoinOp(Operator left, Operator right, Expr condition, Statement.Join.Kind kind) {
        this.left = left;
        this.right = right;
        this.condition = condition;
        this.kind = kind;
        this.leftWidth = left.schema().size();
        this.rightWidth = right.schema().size();
        this.schema = new ArrayList<>(leftWidth + rightWidth);
        schema.addAll(left.schema());
        schema.addAll(right.schema());
    }

    @Override
    public void open() {
        left.open();
        right.open();
        rightRows = new ArrayList<>();
        Object[] r;
        while ((r = right.next()) != null) rightRows.add(r);
        right.close();
        currentLeft = null;
        rightIdx = 0;
    }

    @Override
    public Object[] next() {
        while (true) {
            if (currentLeft == null) {
                currentLeft = left.next();
                if (currentLeft == null) return null;
                rightIdx = 0;
                matchedCurrent = false;
            }
            while (rightIdx < rightRows.size()) {
                Object[] rr = rightRows.get(rightIdx++);
                Object[] combined = concat(currentLeft, rr);
                if (Evaluator.truthy(Evaluator.eval(condition, combined, schema))) {
                    matchedCurrent = true;
                    return combined;
                }
            }
            // right exhausted for this left
            boolean emitNull = kind == Statement.Join.Kind.LEFT && !matchedCurrent;
            Object[] result = emitNull ? concat(currentLeft, new Object[rightWidth]) : null;
            currentLeft = null;
            if (result != null) return result;
        }
    }

    private Object[] concat(Object[] l, Object[] r) {
        Object[] out = new Object[leftWidth + rightWidth];
        System.arraycopy(l, 0, out, 0, leftWidth);
        System.arraycopy(r, 0, out, leftWidth, rightWidth);
        return out;
    }

    @Override public void close() { left.close(); }

    @Override public List<Column> schema() { return schema; }
}
