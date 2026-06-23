package minidb.planner;

import minidb.parser.ast.Expr;
import minidb.parser.ast.Statement;
import minidb.storage.Column;
import minidb.storage.Database;
import minidb.storage.Table;

import java.util.ArrayList;
import java.util.List;

/** Turns a SELECT AST into a logical plan tree, then hands it to the {@link Optimizer}. */
public class Planner {
    private final Database db;
    private final Optimizer optimizer;

    public Planner(Database db) {
        this.db = db;
        this.optimizer = new Optimizer(db);
    }

    public Plan plan(Statement.Select s) {
        return plan(s, true);
    }

    public Plan plan(Statement.Select s, boolean optimize) {
        // --- base: scans + joins ---
        Plan base = new Plan.Scan(s.from.table, s.from.effectiveName(), db.get(s.from.table));
        for (Statement.Join j : s.joins) {
            Plan right = new Plan.Scan(j.right.table, j.right.effectiveName(), db.get(j.right.table));
            base = new Plan.Join(j.kind, j.on, base, right);
        }
        if (s.where != null) {
            base = new Plan.Filter(s.where, base);
        }

        // --- aggregation ---
        boolean aggregate = !s.groupBy.isEmpty() || hasAggregate(s);
        Plan top = base;
        if (aggregate) {
            List<Expr.Aggregate> aggs = collectAllAggregates(s);
            top = new Plan.Aggregate(s.groupBy, aggs, top);
            if (s.having != null) {
                top = new Plan.Filter(s.having, top);
            }
        }

        // --- order by ---
        if (!s.orderBy.isEmpty()) {
            top = new Plan.Sort(s.orderBy, top);
        }

        // --- projection ---
        List<Expr.SelectItem> projected = expandStars(s.items, s);
        top = new Plan.Project(projected, top);

        // --- limit ---
        if (s.limit != null) {
            top = new Plan.Limit(s.limit, top);
        }

        return optimize ? optimizer.optimize(top) : top;
    }

    private boolean hasAggregate(Statement.Select s) {
        for (Expr.SelectItem it : s.items) {
            if (ExprUtil.containsAggregate(it.expr)) return true;
        }
        if (s.having != null && ExprUtil.containsAggregate(s.having)) return true;
        for (Statement.OrderItem o : s.orderBy) {
            if (ExprUtil.containsAggregate(o.expr)) return true;
        }
        return false;
    }

    private List<Expr.Aggregate> collectAllAggregates(Statement.Select s) {
        List<Expr.Aggregate> aggs = new ArrayList<>();
        for (Expr.SelectItem it : s.items) ExprUtil.collectAggregates(it.expr, aggs);
        if (s.having != null) ExprUtil.collectAggregates(s.having, aggs);
        for (Statement.OrderItem o : s.orderBy) ExprUtil.collectAggregates(o.expr, aggs);
        // de-duplicate by textual signature
        List<Expr.Aggregate> distinct = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (Expr.Aggregate a : aggs) {
            String sig = a.toString();
            if (!seen.contains(sig)) { seen.add(sig); distinct.add(a); }
        }
        return distinct;
    }

    /** Replace SELECT * / t.* with explicit column items resolved from table schemas. */
    private List<Expr.SelectItem> expandStars(List<Expr.SelectItem> items, Statement.Select s) {
        List<Expr.SelectItem> out = new ArrayList<>();
        for (Expr.SelectItem it : items) {
            if (it.expr instanceof Expr.Star) {
                String starTable = ((Expr.Star) it.expr).table;
                for (Column c : baseColumns(s)) {
                    if (starTable == null || starTable.equalsIgnoreCase(c.table)) {
                        out.add(new Expr.SelectItem(new Expr.Column(c.table, c.name), null));
                    }
                }
            } else {
                out.add(it);
            }
        }
        return out;
    }

    /** Combined column list of the FROM table plus all JOIN tables, qualified by alias. */
    private List<Column> baseColumns(Statement.Select s) {
        List<Column> cols = new ArrayList<>();
        addTableColumns(cols, s.from.table, s.from.effectiveName());
        for (Statement.Join j : s.joins) {
            addTableColumns(cols, j.right.table, j.right.effectiveName());
        }
        return cols;
    }

    private void addTableColumns(List<Column> cols, String tableName, String alias) {
        Table t = db.get(tableName);
        for (Column c : t.columns) {
            cols.add(new Column(alias, c.name, c.type));
        }
    }
}
