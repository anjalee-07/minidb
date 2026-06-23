package minidb.execution;

import minidb.parser.ast.Expr;
import minidb.storage.Column;
import minidb.storage.DataType;

import java.util.ArrayList;
import java.util.List;

/** Evaluates the SELECT list, producing the final output columns. */
public class ProjectOp implements Operator {
    private final Operator child;
    private final List<Expr.SelectItem> items;
    private final List<Column> schema;

    public ProjectOp(Operator child, List<Expr.SelectItem> items) {
        this.child = child;
        this.items = items;
        this.schema = buildSchema(child.schema());
    }

    private List<Column> buildSchema(List<Column> childSchema) {
        List<Column> out = new ArrayList<>(items.size());
        for (Expr.SelectItem it : items) {
            DataType type = DataType.VARCHAR;
            if (it.expr instanceof Expr.Column) {
                try {
                    int idx = Evaluator.resolve((Expr.Column) it.expr, childSchema);
                    type = childSchema.get(idx).type;
                } catch (RuntimeException ignored) { }
            } else if (it.expr instanceof Expr.Aggregate) {
                String func = ((Expr.Aggregate) it.expr).func;
                type = func.equals("COUNT") ? DataType.INT : DataType.FLOAT;
            }
            out.add(new Column(null, it.outputName(), type));
        }
        return out;
    }

    @Override public void open() { child.open(); }

    @Override
    public Object[] next() {
        Object[] row = child.next();
        if (row == null) return null;
        List<Column> cs = child.schema();
        Object[] out = new Object[items.size()];
        for (int i = 0; i < items.size(); i++) {
            out[i] = Evaluator.eval(items.get(i).expr, row, cs);
        }
        return out;
    }

    @Override public void close() { child.close(); }

    @Override public List<Column> schema() { return schema; }
}
