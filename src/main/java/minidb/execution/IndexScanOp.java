package minidb.execution;

import minidb.parser.ast.Expr;
import minidb.planner.Plan;
import minidb.storage.Column;

import java.util.ArrayList;
import java.util.List;

/** Scans only the rows an index points at, then applies any leftover predicate. */
public class IndexScanOp implements Operator {
    private final Plan.IndexScan plan;
    private final List<Column> schema;
    private List<Integer> positions;
    private int cursor;

    public IndexScanOp(Plan.IndexScan plan) {
        this.plan = plan;
        this.schema = new ArrayList<>(plan.table.columns.size());
        for (Column c : plan.table.columns) {
            schema.add(new Column(plan.alias, c.name, c.type));
        }
    }

    @Override
    public void open() {
        if (plan.op.equals("=")) {
            positions = plan.index.lookup(plan.key);
        } else {
            positions = plan.index.range(plan.low, plan.lowInc, plan.high, plan.highInc);
        }
        cursor = 0;
    }

    @Override
    public Object[] next() {
        while (cursor < positions.size()) {
            Object[] row = plan.table.rows.get(positions.get(cursor++));
            if (plan.residual == null || Evaluator.truthy(Evaluator.eval(plan.residual, row, schema))) {
                return row;
            }
        }
        return null;
    }

    @Override public void close() {}

    @Override public List<Column> schema() { return schema; }
}
