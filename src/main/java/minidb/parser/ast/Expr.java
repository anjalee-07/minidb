package minidb.parser.ast;

import java.util.List;

/** Expression AST nodes used in SELECT lists, WHERE, ON, HAVING and ORDER BY. */
public interface Expr {

    /** A column reference, optionally qualified by a table name/alias. */
    final class Column implements Expr {
        public final String table; // may be null
        public final String name;
        public Column(String table, String name) {
            this.table = table;
            this.name = name;
        }
        public String qualified() {
            return table == null ? name : table + "." + name;
        }
        @Override public String toString() { return qualified(); }
    }

    /** A literal value (number, string, boolean or null). */
    final class Literal implements Expr {
        public final Object value; // Long, Double, String, Boolean or null
        public Literal(Object value) { this.value = value; }
        @Override public String toString() {
            if (value == null) return "NULL";
            if (value instanceof String) return "'" + value + "'";
            return value.toString();
        }
    }

    /** Binary comparison or arithmetic: =, !=, <, >, <=, >=, +, -, *, / . */
    final class Binary implements Expr {
        public final String op;
        public final Expr left;
        public final Expr right;
        public Binary(String op, Expr left, Expr right) {
            this.op = op;
            this.left = left;
            this.right = right;
        }
        @Override public String toString() { return "(" + left + " " + op + " " + right + ")"; }
    }

    /** Logical AND / OR. */
    final class Logical implements Expr {
        public final String op; // AND | OR
        public final Expr left;
        public final Expr right;
        public Logical(String op, Expr left, Expr right) {
            this.op = op;
            this.left = left;
            this.right = right;
        }
        @Override public String toString() { return "(" + left + " " + op + " " + right + ")"; }
    }

    /** Logical NOT. */
    final class Not implements Expr {
        public final Expr operand;
        public Not(Expr operand) { this.operand = operand; }
        @Override public String toString() { return "NOT " + operand; }
    }

    /** IS NULL / IS NOT NULL. */
    final class IsNull implements Expr {
        public final Expr operand;
        public final boolean negated;
        public IsNull(Expr operand, boolean negated) {
            this.operand = operand;
            this.negated = negated;
        }
        @Override public String toString() { return operand + (negated ? " IS NOT NULL" : " IS NULL"); }
    }

    /** An aggregate function call: COUNT/SUM/AVG/MIN/MAX. arg is null for COUNT(*). */
    final class Aggregate implements Expr {
        public final String func; // upper-case
        public final Expr arg;    // null means '*'
        public final boolean star;
        public Aggregate(String func, Expr arg, boolean star) {
            this.func = func;
            this.arg = arg;
            this.star = star;
        }
        @Override public String toString() {
            return func + "(" + (star ? "*" : String.valueOf(arg)) + ")";
        }
    }

    /** SELECT * (all columns). */
    final class Star implements Expr {
        public final String table; // qualified star like t.* (may be null)
        public Star(String table) { this.table = table; }
        @Override public String toString() { return (table == null ? "" : table + ".") + "*"; }
    }

    /** A projected item in the SELECT list with an optional alias. */
    final class SelectItem {
        public final Expr expr;
        public final String alias; // may be null
        public SelectItem(Expr expr, String alias) {
            this.expr = expr;
            this.alias = alias;
        }
        /** Best display name for this column in the result schema. */
        public String outputName() {
            if (alias != null) return alias;
            if (expr instanceof Column) return ((Column) expr).name;
            return expr.toString();
        }
    }

    /** Helper to flatten an AND tree into a list of conjuncts. */
    static void collectConjuncts(Expr e, List<Expr> out) {
        if (e instanceof Logical && ((Logical) e).op.equals("AND")) {
            collectConjuncts(((Logical) e).left, out);
            collectConjuncts(((Logical) e).right, out);
        } else if (e != null) {
            out.add(e);
        }
    }
}
