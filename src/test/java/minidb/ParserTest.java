package minidb;

import minidb.parser.ParseException;
import minidb.parser.Parser;
import minidb.parser.ast.Expr;
import minidb.parser.ast.Statement;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Unit tests for the recursive descent parser. */
class ParserTest {

    private Statement parse(String sql) {
        return new Parser(sql).parse();
    }

    @Test
    void parsesSimpleSelect() {
        Statement s = parse("SELECT name, age FROM users WHERE age > 25");
        assertTrue(s instanceof Statement.Select);
        Statement.Select sel = (Statement.Select) s;
        assertEquals(2, sel.items.size());
        assertEquals("users", sel.from.table);
        assertNotNull(sel.where);
    }

    @Test
    void parsesAliasesAndQualifiedColumns() {
        Statement.Select s = (Statement.Select) parse(
            "SELECT e.name AS who FROM employees e WHERE e.salary >= 1000");
        assertEquals("who", s.items.get(0).alias);
        Expr.Column col = (Expr.Column) s.items.get(0).expr;
        assertEquals("e", col.table);
        assertEquals("name", col.name);
    }

    @Test
    void andBindsTighterThanOr() {
        Statement.Select s = (Statement.Select) parse(
            "SELECT a FROM t WHERE a = 1 OR a = 2 AND a = 3");
        // top of tree should be an OR
        assertTrue(s.where instanceof Expr.Logical);
        assertEquals("OR", ((Expr.Logical) s.where).op);
    }

    @Test
    void parsesJoinKinds() {
        Statement.Select s = (Statement.Select) parse(
            "SELECT * FROM a JOIN b ON a.id = b.id LEFT JOIN c ON b.id = c.id");
        assertEquals(2, s.joins.size());
        assertEquals(Statement.Join.Kind.INNER, s.joins.get(0).kind);
        assertEquals(Statement.Join.Kind.LEFT, s.joins.get(1).kind);
    }

    @Test
    void parsesGroupByHavingOrderLimit() {
        Statement.Select s = (Statement.Select) parse(
            "SELECT dept, COUNT(*) FROM t GROUP BY dept HAVING COUNT(*) > 2 ORDER BY dept DESC LIMIT 10");
        assertEquals(1, s.groupBy.size());
        assertNotNull(s.having);
        assertEquals(1, s.orderBy.size());
        assertFalse(s.orderBy.get(0).ascending);
        assertEquals(10, s.limit);
    }

    @Test
    void parsesAllAggregateFunctions() {
        Statement.Select s = (Statement.Select) parse(
            "SELECT COUNT(*), SUM(x), AVG(x), MIN(x), MAX(x) FROM t");
        for (Expr.SelectItem it : s.items) {
            assertTrue(it.expr instanceof Expr.Aggregate);
        }
    }

    @Test
    void parsesLoadAndCreateIndexAndExplain() {
        assertTrue(parse("LOAD 'f.csv' AS t") instanceof Statement.Load);
        assertTrue(parse("CREATE INDEX i ON t(c)") instanceof Statement.CreateIndex);
        assertTrue(parse("EXPLAIN SELECT * FROM t") instanceof Statement.Explain);
    }

    @Test
    void rejectsGarbage() {
        assertThrows(ParseException.class, () -> parse("SELECT * FORM t"));
        assertThrows(ParseException.class, () -> parse("SELECT * FROM"));
    }

    @Test
    void handlesComments() {
        Statement s = parse("SELECT a FROM t -- trailing comment\nWHERE a = 1");
        assertTrue(s instanceof Statement.Select);
    }
}
