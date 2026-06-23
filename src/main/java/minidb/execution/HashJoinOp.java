package minidb.execution;

import minidb.parser.ast.Expr;
import minidb.parser.ast.Statement;
import minidb.storage.Column;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Hash join for equi-joins. Builds an in-memory hash table on the right input keyed
 * by {@code rightKey}, then probes it with {@code leftKey} for each left row — O(n+m).
 */
public class HashJoinOp implements Operator {
    private final Operator left;
    private final Operator right;
    private final Expr leftKey;
    private final Expr rightKey;
    private final Statement.Join.Kind kind;
    private final List<Column> schema;
    private final int leftWidth;
    private final int rightWidth;

    private Map<Keys.Key, List<Object[]>> buildTable;
    private Object[] currentLeft;
    private List<Object[]> currentBucket;
    private int bucketIdx;
    private boolean matchedCurrent;

    public HashJoinOp(Operator left, Operator right, Expr leftKey, Expr rightKey, Statement.Join.Kind kind) {
        this.left = left;
        this.right = right;
        this.leftKey = leftKey;
        this.rightKey = rightKey;
        this.kind = kind;
        this.leftWidth = left.schema().size();
        this.rightWidth = right.schema().size();
        this.schema = new ArrayList<>(leftWidth + rightWidth);
        schema.addAll(left.schema());
        schema.addAll(right.schema());
    }

    @Override
    public void open() {
        right.open();
        buildTable = new HashMap<>();
        Object[] r;
        while ((r = right.next()) != null) {
            Object k = Evaluator.eval(rightKey, r, right.schema());
            if (k == null) continue; // NULL keys never match
            buildTable.computeIfAbsent(Keys.of(k), x -> new ArrayList<>()).add(r);
        }
        right.close();
        left.open();
        currentLeft = null;
        currentBucket = null;
    }

    @Override
    public Object[] next() {
        while (true) {
            if (currentLeft == null) {
                currentLeft = left.next();
                if (currentLeft == null) return null;
                Object k = Evaluator.eval(leftKey, currentLeft, left.schema());
                currentBucket = k == null ? null : buildTable.get(Keys.of(k));
                bucketIdx = 0;
                matchedCurrent = false;
            }
            if (currentBucket != null && bucketIdx < currentBucket.size()) {
                Object[] rr = currentBucket.get(bucketIdx++);
                matchedCurrent = true;
                return concat(currentLeft, rr);
            }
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
