package minidb.planner;

import minidb.index.Index;
import minidb.parser.ast.Expr;
import minidb.parser.ast.Statement;
import minidb.storage.Table;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Logical/physical plan node tree. Each node carries enough to execute and to EXPLAIN. */
public abstract class Plan {
    public final List<Plan> children = new ArrayList<>();
    public long estRows = -1;        // estimated output cardinality
    public long actualRows = -1;     // filled in after execution
    public double actualMs = -1;     // filled in after execution

    public abstract String label();

    /** Extra key/value detail shown in EXPLAIN and the JSON plan. */
    public Map<String, String> details() {
        return new LinkedHashMap<>();
    }

    // ---------- leaf scans ----------
    public static final class Scan extends Plan {
        public final String tableName;
        public final String alias;
        public final Table table;
        public Scan(String tableName, String alias, Table table) {
            this.tableName = tableName;
            this.alias = alias;
            this.table = table;
        }
        @Override public String label() { return "TableScan"; }
        @Override public Map<String, String> details() {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("table", tableName + (alias != null && !alias.equalsIgnoreCase(tableName) ? " " + alias : ""));
            m.put("rows", String.valueOf(table.rowCount()));
            return m;
        }
    }

    public static final class IndexScan extends Plan {
        public final String tableName;
        public final String alias;
        public final Table table;
        public final Index index;
        public final String op;        // "=" or "range"
        public final Object key;       // for "="
        public final Object low, high; // for range
        public final boolean lowInc, highInc;
        public final Expr residual;    // leftover predicate to apply after the index lookup (may be null)

        public IndexScan(String tableName, String alias, Table table, Index index,
                         String op, Object key, Object low, boolean lowInc, Object high, boolean highInc,
                         Expr residual) {
            this.tableName = tableName;
            this.alias = alias;
            this.table = table;
            this.index = index;
            this.op = op;
            this.key = key;
            this.low = low;
            this.lowInc = lowInc;
            this.high = high;
            this.highInc = highInc;
            this.residual = residual;
        }
        @Override public String label() { return "IndexScan"; }
        @Override public Map<String, String> details() {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("table", tableName);
            m.put("index", index.name() + " (" + index.kind() + ")");
            if (op.equals("=")) m.put("cond", index.column() + " = " + display(key));
            else {
                StringBuilder sb = new StringBuilder();
                if (low != null) sb.append(display(low)).append(lowInc ? " <= " : " < ");
                sb.append(index.column());
                if (high != null) sb.append(highInc ? " <= " : " < ").append(display(high));
                m.put("cond", sb.toString());
            }
            return m;
        }
    }

    // ---------- pipeline operators ----------
    public static final class Filter extends Plan {
        public final Expr predicate;
        public Filter(Expr predicate, Plan child) {
            this.predicate = predicate;
            children.add(child);
        }
        @Override public String label() { return "Filter"; }
        @Override public Map<String, String> details() {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("predicate", String.valueOf(predicate));
            return m;
        }
    }

    public static final class Join extends Plan {
        public enum Algo { NESTED_LOOP, HASH }
        public final Statement.Join.Kind kind;
        public final Expr condition;
        public Algo algo;
        public Expr leftKey, rightKey; // equi-join keys when algo == HASH
        public Join(Statement.Join.Kind kind, Expr condition, Plan left, Plan right) {
            this.kind = kind;
            this.condition = condition;
            children.add(left);
            children.add(right);
        }
        @Override public String label() {
            return (algo == Algo.HASH ? "HashJoin" : "NestedLoopJoin") + " [" + kind + "]";
        }
        @Override public Map<String, String> details() {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("on", String.valueOf(condition));
            return m;
        }
    }

    public static final class Aggregate extends Plan {
        public final List<Expr> groupKeys;
        public final List<Expr.Aggregate> aggregates;
        public Aggregate(List<Expr> groupKeys, List<Expr.Aggregate> aggregates, Plan child) {
            this.groupKeys = groupKeys;
            this.aggregates = aggregates;
            children.add(child);
        }
        @Override public String label() { return groupKeys.isEmpty() ? "Aggregate" : "HashAggregate"; }
        @Override public Map<String, String> details() {
            Map<String, String> m = new LinkedHashMap<>();
            if (!groupKeys.isEmpty()) m.put("groupBy", join(groupKeys));
            List<String> aggs = new ArrayList<>();
            for (Expr.Aggregate a : aggregates) aggs.add(a.toString());
            if (!aggs.isEmpty()) m.put("aggs", String.join(", ", aggs));
            return m;
        }
    }

    public static final class Sort extends Plan {
        public final List<Statement.OrderItem> keys;
        public Sort(List<Statement.OrderItem> keys, Plan child) {
            this.keys = keys;
            children.add(child);
        }
        @Override public String label() { return "Sort"; }
        @Override public Map<String, String> details() {
            Map<String, String> m = new LinkedHashMap<>();
            List<String> parts = new ArrayList<>();
            for (Statement.OrderItem k : keys) parts.add(k.expr + (k.ascending ? " ASC" : " DESC"));
            m.put("keys", String.join(", ", parts));
            return m;
        }
    }

    public static final class Project extends Plan {
        public final List<Expr.SelectItem> items;
        public Project(List<Expr.SelectItem> items, Plan child) {
            this.items = items;
            children.add(child);
        }
        @Override public String label() { return "Project"; }
        @Override public Map<String, String> details() {
            Map<String, String> m = new LinkedHashMap<>();
            List<String> cols = new ArrayList<>();
            for (Expr.SelectItem it : items) cols.add(it.outputName());
            m.put("columns", String.join(", ", cols));
            return m;
        }
    }

    public static final class Limit extends Plan {
        public final int count;
        public Limit(int count, Plan child) {
            this.count = count;
            children.add(child);
        }
        @Override public String label() { return "Limit"; }
        @Override public Map<String, String> details() {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("count", String.valueOf(count));
            return m;
        }
    }

    private static String join(List<Expr> exprs) {
        List<String> parts = new ArrayList<>();
        for (Expr e : exprs) parts.add(e.toString());
        return String.join(", ", parts);
    }

    private static String display(Object v) {
        if (v instanceof String) return "'" + v + "'";
        return String.valueOf(v);
    }
}
