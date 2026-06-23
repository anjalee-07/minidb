package minidb.parser.ast;

import java.util.List;

/** Top-level statement AST nodes. */
public interface Statement {

    /** LOAD 'file.csv' AS name; */
    final class Load implements Statement {
        public final String path;
        public final String alias;
        public Load(String path, String alias) {
            this.path = path;
            this.alias = alias;
        }
    }

    /** CREATE INDEX name ON table(column); */
    final class CreateIndex implements Statement {
        public final String indexName;
        public final String table;
        public final String column;
        public final boolean hash; // USING HASH else B-Tree
        public CreateIndex(String indexName, String table, String column, boolean hash) {
            this.indexName = indexName;
            this.table = table;
            this.column = column;
            this.hash = hash;
        }
    }

    /** EXPLAIN <select>; */
    final class Explain implements Statement {
        public final Select select;
        public Explain(Select select) { this.select = select; }
    }

    /** A table reference in the FROM clause, with optional alias. */
    final class TableRef {
        public final String table;
        public final String alias; // may be null
        public TableRef(String table, String alias) {
            this.table = table;
            this.alias = alias;
        }
        public String effectiveName() {
            return alias != null ? alias : table;
        }
    }

    /** A JOIN clause. */
    final class Join {
        public enum Kind { INNER, LEFT }
        public final Kind kind;
        public final TableRef right;
        public final Expr on;
        public Join(Kind kind, TableRef right, Expr on) {
            this.kind = kind;
            this.right = right;
            this.on = on;
        }
    }

    /** An ORDER BY item. */
    final class OrderItem {
        public final Expr expr;
        public final boolean ascending;
        public OrderItem(Expr expr, boolean ascending) {
            this.expr = expr;
            this.ascending = ascending;
        }
    }

    /** SELECT ... FROM ... [JOIN ...] [WHERE] [GROUP BY] [HAVING] [ORDER BY] [LIMIT]. */
    final class Select implements Statement {
        public List<Expr.SelectItem> items;
        public TableRef from;
        public List<Join> joins;
        public Expr where;            // may be null
        public List<Expr> groupBy;    // may be empty
        public Expr having;           // may be null
        public List<OrderItem> orderBy; // may be empty
        public Integer limit;         // may be null
    }
}
