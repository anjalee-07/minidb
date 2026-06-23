package minidb.execution;

import minidb.parser.ast.Expr;
import minidb.storage.Column;
import minidb.storage.Values;

import java.util.List;

/** Evaluates an {@link Expr} against a single row given the row's schema. */
public final class Evaluator {
    private Evaluator() {}

    /** Resolve the position of a column reference within a schema. */
    public static int resolve(Expr.Column col, List<Column> schema) {
        int match = -1;
        for (int i = 0; i < schema.size(); i++) {
            Column c = schema.get(i);
            if (!c.name.equalsIgnoreCase(col.name)) continue;
            if (col.table == null || (c.table != null && c.table.equalsIgnoreCase(col.table))) {
                if (match != -1 && col.table == null) {
                    // ambiguous unqualified reference — first wins, but flag would go here
                }
                if (match == -1) match = i;
                if (col.table != null) return i;
            }
        }
        if (match == -1) {
            throw new IllegalArgumentException("Unknown column: " + col.qualified());
        }
        return match;
    }

    public static Object eval(Expr e, Object[] row, List<Column> schema) {
        if (e instanceof Expr.Literal) {
            return ((Expr.Literal) e).value;
        }
        if (e instanceof Expr.Column) {
            return row[resolve((Expr.Column) e, schema)];
        }
        if (e instanceof Expr.Aggregate) {
            // after aggregation the value lives in a column named by the aggregate's signature
            int idx = findByName(e.toString(), schema);
            if (idx < 0) throw new IllegalArgumentException("Aggregate not available here: " + e);
            return row[idx];
        }
        if (e instanceof Expr.Binary) {
            return evalBinary((Expr.Binary) e, row, schema);
        }
        if (e instanceof Expr.Logical) {
            Expr.Logical l = (Expr.Logical) e;
            boolean left = truthy(eval(l.left, row, schema));
            if (l.op.equals("AND")) return left && truthy(eval(l.right, row, schema));
            return left || truthy(eval(l.right, row, schema));
        }
        if (e instanceof Expr.Not) {
            return !truthy(eval(((Expr.Not) e).operand, row, schema));
        }
        if (e instanceof Expr.IsNull) {
            Object v = eval(((Expr.IsNull) e).operand, row, schema);
            boolean isNull = v == null;
            return ((Expr.IsNull) e).negated != isNull;
        }
        throw new IllegalArgumentException("Cannot evaluate expression: " + e);
    }

    public static boolean truthy(Object v) {
        return Boolean.TRUE.equals(v);
    }

    private static Object evalBinary(Expr.Binary b, Object[] row, List<Column> schema) {
        Object l = eval(b.left, row, schema);
        Object r = eval(b.right, row, schema);
        switch (b.op) {
            case "=":  return l != null && r != null && Values.compare(l, r) == 0;
            case "!=": return l != null && r != null && Values.compare(l, r) != 0;
            case "<":  return l != null && r != null && Values.compare(l, r) < 0;
            case ">":  return l != null && r != null && Values.compare(l, r) > 0;
            case "<=": return l != null && r != null && Values.compare(l, r) <= 0;
            case ">=": return l != null && r != null && Values.compare(l, r) >= 0;
            default:   return arithmetic(b.op, l, r);
        }
    }

    private static Object arithmetic(String op, Object l, Object r) {
        if (l == null || r == null) return null;
        if (!(l instanceof Number) || !(r instanceof Number)) {
            if (op.equals("+")) return String.valueOf(l) + String.valueOf(r);
            throw new IllegalArgumentException("Arithmetic on non-numbers: " + l + " " + op + " " + r);
        }
        boolean integral = (l instanceof Long) && (r instanceof Long) && !op.equals("/");
        double a = ((Number) l).doubleValue();
        double b = ((Number) r).doubleValue();
        double res;
        switch (op) {
            case "+": res = a + b; break;
            case "-": res = a - b; break;
            case "*": res = a * b; break;
            case "/": res = a / b; break;
            case "%": res = a % b; break;
            default: throw new IllegalArgumentException("Unknown operator: " + op);
        }
        return integral ? (Object) (long) res : (Object) res;
    }

    private static int findByName(String name, List<Column> schema) {
        for (int i = 0; i < schema.size(); i++) {
            if (schema.get(i).name.equalsIgnoreCase(name)) return i;
        }
        return -1;
    }
}
