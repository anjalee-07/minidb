package minidb.planner;

import minidb.index.Index;
import minidb.parser.ast.Expr;
import minidb.storage.Database;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Rule-based optimizer. Applies, in order:
 *   1. Predicate pushdown  — move WHERE conjuncts down to the table they reference.
 *   2. Filter merging       — collapse stacked filters into one.
 *   3. Index selection      — turn Scan+Filter into an IndexScan where an index helps.
 *   4. Join algorithm choice — equi-joins become hash joins, others nested-loop.
 */
public class Optimizer {
    private final Database db;

    public Optimizer(Database db) {
        this.db = db;
    }

    public Plan optimize(Plan root) {
        return rewrite(root);
    }

    private Plan rewrite(Plan n) {
        if (isBase(n)) {
            return optimizeBase(n);
        }
        // wrapper node (Limit/Project/Sort/Aggregate/having-Filter): recurse into children
        for (int i = 0; i < n.children.size(); i++) {
            n.children.set(i, rewrite(n.children.get(i)));
        }
        return n;
    }

    private boolean isBase(Plan n) {
        if (n instanceof Plan.Scan || n instanceof Plan.IndexScan || n instanceof Plan.Join) return true;
        if (n instanceof Plan.Filter) return isBase(n.children.get(0));
        return false;
    }

    private Plan optimizeBase(Plan base) {
        // 1. peel WHERE conjuncts off the top filter
        List<Expr> conjuncts = new ArrayList<>();
        Plan tree = base;
        while (tree instanceof Plan.Filter) {
            Expr.collectConjuncts(((Plan.Filter) tree).predicate, conjuncts);
            tree = tree.children.get(0);
        }
        // 2. choose join algorithms within the (filter-free) join tree
        tree = chooseJoins(tree);
        // 3. push each conjunct down toward the table(s) it references
        for (Expr c : conjuncts) {
            tree = pushPredicate(tree, c, ExprUtil.referencedTables(c));
        }
        // 4. merge stacked filters, then try to use indexes
        tree = mergeFilters(tree);
        tree = selectIndexes(tree);
        return tree;
    }

    private Plan chooseJoins(Plan n) {
        if (n instanceof Plan.Join) {
            Plan.Join j = (Plan.Join) n;
            j.children.set(0, chooseJoins(j.children.get(0)));
            j.children.set(1, chooseJoins(j.children.get(1)));
            Set<String> leftTables = tablesOf(j.children.get(0));
            if (isEquiJoin(j.condition, leftTables)) {
                Expr.Binary b = (Expr.Binary) j.condition;
                boolean leftIsLeft = coveredBy(b.left, leftTables);
                j.leftKey = leftIsLeft ? b.left : b.right;
                j.rightKey = leftIsLeft ? b.right : b.left;
                j.algo = Plan.Join.Algo.HASH;
            } else {
                j.algo = Plan.Join.Algo.NESTED_LOOP;
            }
        }
        return n;
    }

    private boolean isEquiJoin(Expr cond, Set<String> leftTables) {
        if (!(cond instanceof Expr.Binary)) return false;
        Expr.Binary b = (Expr.Binary) cond;
        if (!b.op.equals("=")) return false;
        if (!(b.left instanceof Expr.Column) || !(b.right instanceof Expr.Column)) return false;
        Set<String> lt = ExprUtil.referencedTables(b.left);
        Set<String> rt = ExprUtil.referencedTables(b.right);
        // one side references the left branch, the other references the right branch
        return (subset(lt, leftTables) && disjoint(rt, leftTables))
                || (subset(rt, leftTables) && disjoint(lt, leftTables));
    }

    private Plan pushPredicate(Plan node, Expr conjunct, Set<String> refs) {
        if (node instanceof Plan.Join) {
            Plan.Join j = (Plan.Join) node;
            Set<String> leftTables = tablesOf(j.children.get(0));
            Set<String> rightTables = tablesOf(j.children.get(1));
            boolean inner = j.kind == minidb.parser.ast.Statement.Join.Kind.INNER;
            // Pushing onto the preserved (left) side is always safe. Pushing onto the
            // null-producing (right) side of a LEFT JOIN is NOT — it would change which
            // rows get null-extended (e.g. an "IS NULL" anti-join check). Keep it above.
            if (subset(refs, leftTables)) {
                j.children.set(0, pushPredicate(j.children.get(0), conjunct, refs));
                return j;
            }
            if (subset(refs, rightTables) && inner) {
                j.children.set(1, pushPredicate(j.children.get(1), conjunct, refs));
                return j;
            }
            // spans both sides, or targets the nullable side of an outer join — keep above
            return new Plan.Filter(conjunct, j);
        }
        // scan / index-scan / filter leaf — attach filter directly above
        return new Plan.Filter(conjunct, node);
    }

    private Plan mergeFilters(Plan n) {
        for (int i = 0; i < n.children.size(); i++) {
            n.children.set(i, mergeFilters(n.children.get(i)));
        }
        if (n instanceof Plan.Filter && n.children.get(0) instanceof Plan.Filter) {
            Plan.Filter outer = (Plan.Filter) n;
            Plan.Filter inner = (Plan.Filter) n.children.get(0);
            Expr combined = new Expr.Logical("AND", outer.predicate, inner.predicate);
            return new Plan.Filter(combined, inner.children.get(0));
        }
        return n;
    }

    private Plan selectIndexes(Plan n) {
        for (int i = 0; i < n.children.size(); i++) {
            n.children.set(i, selectIndexes(n.children.get(i)));
        }
        if (n instanceof Plan.Filter && n.children.get(0) instanceof Plan.Scan) {
            Plan.Filter filter = (Plan.Filter) n;
            Plan.Scan scan = (Plan.Scan) n.children.get(0);
            List<Expr> conjuncts = new ArrayList<>();
            Expr.collectConjuncts(filter.predicate, conjuncts);

            for (int k = 0; k < conjuncts.size(); k++) {
                IndexMatch m = matchIndex(scan, conjuncts.get(k));
                if (m != null) {
                    List<Expr> residual = new ArrayList<>(conjuncts);
                    residual.remove(k);
                    Expr residualExpr = andAll(residual);
                    return new Plan.IndexScan(scan.tableName, scan.alias, scan.table, m.index,
                            m.op, m.key, m.low, m.lowInc, m.high, m.highInc, residualExpr);
                }
            }
        }
        return n;
    }

    private static final class IndexMatch {
        Index index; String op; Object key;
        Object low, high; boolean lowInc, highInc;
    }

    private IndexMatch matchIndex(Plan.Scan scan, Expr conjunct) {
        if (!(conjunct instanceof Expr.Binary)) return null;
        Expr.Binary b = (Expr.Binary) conjunct;
        Expr.Column col;
        Object literal;
        boolean flipped;
        if (b.left instanceof Expr.Column && b.right instanceof Expr.Literal) {
            col = (Expr.Column) b.left;
            literal = ((Expr.Literal) b.right).value;
            flipped = false;
        } else if (b.right instanceof Expr.Column && b.left instanceof Expr.Literal) {
            col = (Expr.Column) b.right;
            literal = ((Expr.Literal) b.left).value;
            flipped = true;
        } else {
            return null;
        }
        if (col.table != null && !col.table.equalsIgnoreCase(scan.alias) && !col.table.equalsIgnoreCase(scan.tableName)) {
            return null;
        }
        if (!scan.table.hasIndex(col.name)) return null;
        Index idx = scan.table.getIndex(col.name);
        if (literal == null) return null;

        String op = b.op;
        if (flipped) op = flip(op);

        IndexMatch m = new IndexMatch();
        m.index = idx;
        if (op.equals("=")) {
            m.op = "=";
            m.key = literal;
            return m;
        }
        if (!idx.supportsRange()) return null; // hash index can only do equality
        m.op = "range";
        switch (op) {
            case ">":  m.low = literal; m.lowInc = false; break;
            case ">=": m.low = literal; m.lowInc = true; break;
            case "<":  m.high = literal; m.highInc = false; break;
            case "<=": m.high = literal; m.highInc = true; break;
            default: return null;
        }
        return m;
    }

    private String flip(String op) {
        switch (op) {
            case "<": return ">";
            case ">": return "<";
            case "<=": return ">=";
            case ">=": return "<=";
            default: return op;
        }
    }

    // ---- small set helpers ----
    private Set<String> tablesOf(Plan n) {
        Set<String> out = new HashSet<>();
        collectTables(n, out);
        return out;
    }

    private void collectTables(Plan n, Set<String> out) {
        if (n instanceof Plan.Scan) {
            out.add(((Plan.Scan) n).alias.toLowerCase());
        } else if (n instanceof Plan.IndexScan) {
            out.add(((Plan.IndexScan) n).alias.toLowerCase());
        } else {
            for (Plan c : n.children) collectTables(c, out);
        }
    }

    private boolean coveredBy(Expr e, Set<String> tables) {
        return subset(ExprUtil.referencedTables(e), tables);
    }

    private boolean subset(Set<String> a, Set<String> b) {
        return b.containsAll(a);
    }

    private boolean disjoint(Set<String> a, Set<String> b) {
        for (String s : a) if (b.contains(s)) return false;
        return true;
    }

    private Expr andAll(List<Expr> conjuncts) {
        if (conjuncts.isEmpty()) return null;
        Expr e = conjuncts.get(0);
        for (int i = 1; i < conjuncts.size(); i++) {
            e = new Expr.Logical("AND", e, conjuncts.get(i));
        }
        return e;
    }
}
