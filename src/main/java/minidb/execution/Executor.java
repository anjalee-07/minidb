package minidb.execution;

import minidb.planner.Plan;

import java.util.ArrayList;
import java.util.List;

/** Translates a {@link Plan} tree into an operator tree and runs it. */
public class Executor {

    /** Build the (metered) operator tree for a plan. */
    public Operator build(Plan node) {
        Operator op;
        if (node instanceof Plan.Scan) {
            Plan.Scan s = (Plan.Scan) node;
            op = new TableScanOp(s.table, s.alias);
        } else if (node instanceof Plan.IndexScan) {
            op = new IndexScanOp((Plan.IndexScan) node);
        } else if (node instanceof Plan.Filter) {
            Plan.Filter f = (Plan.Filter) node;
            op = new FilterOp(build(f.children.get(0)), f.predicate);
        } else if (node instanceof Plan.Join) {
            Plan.Join j = (Plan.Join) node;
            Operator left = build(j.children.get(0));
            Operator right = build(j.children.get(1));
            if (j.algo == Plan.Join.Algo.HASH) {
                op = new HashJoinOp(left, right, j.leftKey, j.rightKey, j.kind);
            } else {
                op = new NestedLoopJoinOp(left, right, j.condition, j.kind);
            }
        } else if (node instanceof Plan.Aggregate) {
            Plan.Aggregate a = (Plan.Aggregate) node;
            op = new AggregateOp(build(a.children.get(0)), a.groupKeys, a.aggregates);
        } else if (node instanceof Plan.Sort) {
            Plan.Sort s = (Plan.Sort) node;
            op = new SortOp(build(s.children.get(0)), s.keys);
        } else if (node instanceof Plan.Project) {
            Plan.Project p = (Plan.Project) node;
            op = new ProjectOp(build(p.children.get(0)), p.items);
        } else if (node instanceof Plan.Limit) {
            Plan.Limit l = (Plan.Limit) node;
            op = new LimitOp(build(l.children.get(0)), l.count);
        } else {
            throw new IllegalStateException("Unknown plan node: " + node.getClass());
        }
        return new MeteredOperator(op, node);
    }

    /** Execute a plan, materializing all rows into a {@link ResultSet}. */
    public ResultSet execute(Plan root) {
        Operator op = build(root);
        long t0 = System.nanoTime();
        op.open();
        List<Object[]> rows = new ArrayList<>();
        Object[] row;
        while ((row = op.next()) != null) {
            rows.add(row);
        }
        op.close();
        ResultSet rs = new ResultSet(op.schema(), rows);
        rs.elapsedMs = (System.nanoTime() - t0) / 1_000_000.0;
        return rs;
    }
}
