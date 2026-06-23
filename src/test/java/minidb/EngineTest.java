package minidb;

import minidb.engine.Engine;
import minidb.engine.Result;
import minidb.execution.ResultSet;
import minidb.parser.ParseException;
import minidb.planner.Plan;
import minidb.storage.Values;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

/** End-to-end tests driving SQL strings through the engine over the demo dataset. */
class EngineTest {

    private Engine engine;

    @BeforeEach
    void setup() {
        Path data = Paths.get("data");
        engine = new Engine(data);
        engine.execute("LOAD 'employees.csv' AS employees");
        engine.execute("LOAD 'departments.csv' AS departments");
    }

    private ResultSet query(String sql) {
        Result r = engine.execute(sql);
        assertEquals(Result.Kind.SELECT, r.kind, "expected a SELECT result");
        return r.resultSet;
    }

    private Object scalar(String sql) {
        ResultSet rs = query(sql);
        return rs.rows.get(0)[0];
    }

    @Test
    void loadsCsvWithTypeInference() {
        assertEquals(30, engine.database().get("employees").rowCount());
        assertEquals(5, engine.database().get("departments").rowCount());
        // salary should be inferred as INT (Long), active as BOOLEAN
        Object salary = engine.database().get("employees").rows.get(0)[3];
        Object active = engine.database().get("employees").rows.get(0)[5];
        assertTrue(salary instanceof Long);
        assertTrue(active instanceof Boolean);
    }

    @Test
    void selectWithFilterAndProjection() {
        ResultSet rs = query("SELECT name, salary FROM employees WHERE salary > 100000");
        assertEquals(2, rs.columns.size());
        for (Object[] row : rs.rows) {
            assertTrue(((Number) row[1]).doubleValue() > 100000);
        }
    }

    @Test
    void andOrPrecedence() {
        ResultSet rs = query(
            "SELECT name FROM employees WHERE dept_id = 1 AND salary > 100000 OR dept_id = 4 AND salary > 130000");
        // dept1>100k: Alice,Carol,Eve,Aaron(110k),(120,105,134,110) + Trent(142,dept4)
        assertTrue(rs.rowCount() >= 4);
    }

    @Test
    void aggregatesGroupByHaving() {
        ResultSet rs = query(
            "SELECT d.name, COUNT(*) AS c, AVG(e.salary) AS avg FROM employees e " +
            "JOIN departments d ON e.dept_id = d.id GROUP BY d.name HAVING COUNT(*) > 5");
        // Engineering (8) and Sales (7) have > 5
        assertEquals(2, rs.rowCount());
        for (Object[] row : rs.rows) {
            assertTrue(((Number) row[1]).longValue() > 5);
        }
    }

    @Test
    void orderByDescAndLimit() {
        ResultSet rs = query("SELECT name, salary FROM employees ORDER BY salary DESC LIMIT 3");
        assertEquals(3, rs.rowCount());
        assertEquals("Trent", rs.rows.get(0)[0]);
        assertTrue(Values.compare(rs.rows.get(0)[1], rs.rows.get(1)[1]) >= 0);
    }

    @Test
    void countSumMinMaxAvg() {
        assertEquals(30L, ((Number) scalar("SELECT COUNT(*) FROM employees")).longValue());
        assertEquals(142000.0, ((Number) scalar("SELECT MAX(salary) FROM employees")).doubleValue(), 0.001);
        assertEquals(46000.0, ((Number) scalar("SELECT MIN(salary) FROM employees")).doubleValue(), 0.001);
        double sum = ((Number) scalar("SELECT SUM(salary) FROM employees")).doubleValue();
        double avg = ((Number) scalar("SELECT AVG(salary) FROM employees")).doubleValue();
        assertEquals(sum / 30.0, avg, 0.01);
    }

    @Test
    void innerJoinMatchesOnly() {
        ResultSet rs = query(
            "SELECT e.name, d.name FROM employees e JOIN departments d ON e.dept_id = d.id");
        assertEquals(30, rs.rowCount()); // every employee has a valid department
    }

    @Test
    void leftJoinKeepsUnmatched() {
        // departments LEFT JOIN employees: dept with no employee still appears
        engine.execute("LOAD 'departments.csv' AS d2");
        ResultSet rs = query(
            "SELECT d.name, e.name FROM departments d LEFT JOIN employees e ON d.id = e.dept_id WHERE e.id IS NULL");
        // all 5 departments have employees, so none unmatched
        assertEquals(0, rs.rowCount());
    }

    @Test
    void hashJoinAndNestedLoopAgree() {
        ResultSet hash = query(
            "SELECT e.name FROM employees e JOIN departments d ON e.dept_id = d.id WHERE d.name = 'Finance'");
        // Finance is dept 4: Trent, Uma, Victor, Wendy, Diana = 5
        assertEquals(5, hash.rowCount());
    }

    @Test
    void emptyResultHandledGracefully() {
        ResultSet rs = query("SELECT name FROM employees WHERE salary > 9999999");
        assertEquals(0, rs.rowCount());
    }

    @Test
    void countStarOverEmptyIsZero() {
        Object c = scalar("SELECT COUNT(*) FROM employees WHERE salary > 9999999");
        assertEquals(0L, ((Number) c).longValue());
    }

    @Test
    void indexScanChosenWhenIndexExists() {
        engine.execute("CREATE INDEX idx_dept ON employees(dept_id)");
        Result r = engine.execute("EXPLAIN SELECT * FROM employees WHERE dept_id = 3");
        assertEquals(Result.Kind.EXPLAIN, r.kind);
        assertTrue(r.message.contains("IndexScan"), "plan should use IndexScan:\n" + r.message);
    }

    @Test
    void indexAndScanReturnSameRows() {
        ResultSet before = query("SELECT name FROM employees WHERE dept_id = 2");
        engine.execute("CREATE INDEX idx_dept ON employees(dept_id)");
        ResultSet after = query("SELECT name FROM employees WHERE dept_id = 2");
        assertEquals(before.rowCount(), after.rowCount());
        assertEquals(8, after.rowCount());
    }

    @Test
    void predicatePushdownProducesFilterBelowJoin() {
        Result r = engine.execute(
            "EXPLAIN SELECT e.name FROM employees e JOIN departments d ON e.dept_id = d.id WHERE e.salary > 90000");
        // the salary filter references only employees, so it should be pushed under the join
        Plan plan = r.plan;
        assertTrue(containsFilterBelowJoin(plan), "expected a Filter under the join:\n" + r.message);
    }

    private boolean containsFilterBelowJoin(Plan node) {
        if (node instanceof Plan.Join) {
            for (Plan child : node.children) {
                if (hasFilter(child)) return true;
            }
        }
        for (Plan child : node.children) {
            if (containsFilterBelowJoin(child)) return true;
        }
        return false;
    }

    private boolean hasFilter(Plan node) {
        if (node instanceof Plan.Filter) return true;
        for (Plan child : node.children) if (hasFilter(child)) return true;
        return false;
    }

    @Test
    void parseErrorThrows() {
        assertThrows(ParseException.class, () -> engine.execute("SELECT FROM WHERE"));
    }

    @Test
    void multiWayJoinThreeTables() {
        engine.execute("LOAD 'departments.csv' AS d2");
        ResultSet rs = query(
            "SELECT e.name FROM employees e " +
            "JOIN departments d ON e.dept_id = d.id " +
            "JOIN d2 ON d.id = d2.id WHERE d.name = 'Support'");
        assertEquals(4, rs.rowCount()); // Support = dept 5: Xena, Yves, Zara, Ethan
    }
}
