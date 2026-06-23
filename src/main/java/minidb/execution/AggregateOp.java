package minidb.execution;

import minidb.parser.ast.Expr;
import minidb.storage.Column;
import minidb.storage.DataType;
import minidb.storage.Values;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Hash aggregation. Buffers child rows into groups keyed by the GROUP BY expressions,
 * maintaining running aggregates per group. Emits one row per group:
 * {@code [group keys...] ++ [aggregate results...]}.
 */
public class AggregateOp implements Operator {
    private final Operator child;
    private final List<Expr> groupKeys;
    private final List<Expr.Aggregate> aggregates;
    private final List<Column> schema;

    private List<Object[]> output;
    private int pos;

    public AggregateOp(Operator child, List<Expr> groupKeys, List<Expr.Aggregate> aggregates) {
        this.child = child;
        this.groupKeys = groupKeys;
        this.aggregates = aggregates;
        this.schema = buildSchema(child.schema());
    }

    private List<Column> buildSchema(List<Column> childSchema) {
        List<Column> out = new ArrayList<>();
        for (Expr g : groupKeys) {
            if (g instanceof Expr.Column) {
                int idx = Evaluator.resolve((Expr.Column) g, childSchema);
                Column c = childSchema.get(idx);
                out.add(new Column(c.table, c.name, c.type));
            } else {
                out.add(new Column(null, g.toString(), DataType.FLOAT));
            }
        }
        for (Expr.Aggregate a : aggregates) {
            DataType t;
            switch (a.func) {
                case "COUNT": t = DataType.INT; break;
                case "AVG":   t = DataType.FLOAT; break;
                default:      t = DataType.FLOAT; break; // SUM/MIN/MAX
            }
            out.add(new Column(null, a.toString(), t));
        }
        return out;
    }

    private static final class Group {
        Object[] keyVals;
        long rowCount = 0;
        long[] cnt;
        double[] sum;
        Object[] minmax;
        Group(int n) {
            cnt = new long[n];
            sum = new double[n];
            minmax = new Object[n];
        }
    }

    @Override
    public void open() {
        child.open();
        List<Column> cs = child.schema();
        Map<Keys.Key, Group> groups = new LinkedHashMap<>();
        int na = aggregates.size();

        Object[] row;
        while ((row = child.next()) != null) {
            Object[] keyVals = new Object[groupKeys.size()];
            for (int i = 0; i < groupKeys.size(); i++) {
                keyVals[i] = Evaluator.eval(groupKeys.get(i), row, cs);
            }
            Keys.Key key = Keys.of(keyVals);
            Group g = groups.get(key);
            if (g == null) {
                g = new Group(na);
                g.keyVals = keyVals;
                groups.put(key, g);
            }
            g.rowCount++;
            for (int a = 0; a < na; a++) {
                Expr.Aggregate agg = aggregates.get(a);
                if (agg.star) continue; // COUNT(*)
                Object v = Evaluator.eval(agg.arg, row, cs);
                if (v == null) continue;
                g.cnt[a]++;
                if (v instanceof Number) g.sum[a] += ((Number) v).doubleValue();
                switch (agg.func) {
                    case "MIN": if (g.minmax[a] == null || Values.compare(v, g.minmax[a]) < 0) g.minmax[a] = v; break;
                    case "MAX": if (g.minmax[a] == null || Values.compare(v, g.minmax[a]) > 0) g.minmax[a] = v; break;
                    default: break;
                }
            }
        }
        child.close();

        // global aggregate over empty input still yields one row
        if (groups.isEmpty() && groupKeys.isEmpty()) {
            Group g = new Group(na);
            g.keyVals = new Object[0];
            groups.put(Keys.of(new Object[0]), g);
        }

        output = new ArrayList<>(groups.size());
        for (Group g : groups.values()) {
            output.add(emit(g));
        }
        pos = 0;
    }

    private Object[] emit(Group g) {
        Object[] out = new Object[groupKeys.size() + aggregates.size()];
        int i = 0;
        for (; i < groupKeys.size(); i++) out[i] = g.keyVals[i];
        for (int a = 0; a < aggregates.size(); a++) {
            Expr.Aggregate agg = aggregates.get(a);
            Object result;
            switch (agg.func) {
                case "COUNT": result = agg.star ? g.rowCount : g.cnt[a]; break;
                case "SUM":   result = g.cnt[a] == 0 ? null : g.sum[a]; break;
                case "AVG":   result = g.cnt[a] == 0 ? null : g.sum[a] / g.cnt[a]; break;
                case "MIN":
                case "MAX":   result = g.minmax[a]; break;
                default: result = null;
            }
            out[i + a] = result;
        }
        return out;
    }

    @Override
    public Object[] next() {
        if (pos >= output.size()) return null;
        return output.get(pos++);
    }

    @Override public void close() {}

    @Override public List<Column> schema() { return schema; }
}
