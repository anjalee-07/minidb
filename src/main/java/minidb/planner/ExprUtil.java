package minidb.planner;

import minidb.parser.ast.Expr;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Static helpers for walking expression trees. */
public final class ExprUtil {
    private ExprUtil() {}

    /** Collect all aggregate calls in an expression. */
    public static void collectAggregates(Expr e, List<Expr.Aggregate> out) {
        if (e == null) return;
        if (e instanceof Expr.Aggregate) {
            out.add((Expr.Aggregate) e);
            return; // nested aggregates not supported; treat arg as opaque
        } else if (e instanceof Expr.Binary) {
            collectAggregates(((Expr.Binary) e).left, out);
            collectAggregates(((Expr.Binary) e).right, out);
        } else if (e instanceof Expr.Logical) {
            collectAggregates(((Expr.Logical) e).left, out);
            collectAggregates(((Expr.Logical) e).right, out);
        } else if (e instanceof Expr.Not) {
            collectAggregates(((Expr.Not) e).operand, out);
        } else if (e instanceof Expr.IsNull) {
            collectAggregates(((Expr.IsNull) e).operand, out);
        }
    }

    public static boolean containsAggregate(Expr e) {
        if (e == null) return false;
        if (e instanceof Expr.Aggregate) return true;
        if (e instanceof Expr.Binary) return containsAggregate(((Expr.Binary) e).left) || containsAggregate(((Expr.Binary) e).right);
        if (e instanceof Expr.Logical) return containsAggregate(((Expr.Logical) e).left) || containsAggregate(((Expr.Logical) e).right);
        if (e instanceof Expr.Not) return containsAggregate(((Expr.Not) e).operand);
        if (e instanceof Expr.IsNull) return containsAggregate(((Expr.IsNull) e).operand);
        return false;
    }

    /** Table aliases/names referenced by the columns within an expression. */
    public static Set<String> referencedTables(Expr e) {
        Set<String> tables = new HashSet<>();
        collectTables(e, tables);
        return tables;
    }

    private static void collectTables(Expr e, Set<String> out) {
        if (e == null) return;
        if (e instanceof Expr.Column) {
            String t = ((Expr.Column) e).table;
            if (t != null) out.add(t.toLowerCase());
        } else if (e instanceof Expr.Binary) {
            collectTables(((Expr.Binary) e).left, out);
            collectTables(((Expr.Binary) e).right, out);
        } else if (e instanceof Expr.Logical) {
            collectTables(((Expr.Logical) e).left, out);
            collectTables(((Expr.Logical) e).right, out);
        } else if (e instanceof Expr.Not) {
            collectTables(((Expr.Not) e).operand, out);
        } else if (e instanceof Expr.IsNull) {
            collectTables(((Expr.IsNull) e).operand, out);
        } else if (e instanceof Expr.Aggregate) {
            collectTables(((Expr.Aggregate) e).arg, out);
        }
    }
}
