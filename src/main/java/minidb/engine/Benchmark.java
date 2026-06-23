package minidb.engine;

import minidb.execution.Executor;
import minidb.execution.ResultSet;
import minidb.index.BTreeIndex;
import minidb.parser.Parser;
import minidb.parser.ast.Statement;
import minidb.planner.Planner;
import minidb.storage.Column;
import minidb.storage.Database;
import minidb.storage.DataType;
import minidb.storage.Table;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Generates synthetic datasets of varying size and times a point-lookup query with
 * and without a B-Tree index, to demonstrate the index speedup.
 */
public class Benchmark {

    public static final class Point {
        public final int rows;
        public final double tableScanMs;
        public final double indexScanMs;
        public final double speedup;
        public Point(int rows, double tableScanMs, double indexScanMs) {
            this.rows = rows;
            this.tableScanMs = tableScanMs;
            this.indexScanMs = indexScanMs;
            this.speedup = indexScanMs == 0 ? 0 : tableScanMs / indexScanMs;
        }
    }

    private static final int[] DEFAULT_SIZES = {10_000, 50_000, 100_000, 500_000};

    public List<Point> run() {
        return run(DEFAULT_SIZES, 5);
    }

    public List<Point> run(int[] sizes, int repeats) {
        List<Point> points = new ArrayList<>();
        for (int size : sizes) {
            points.add(measure(size, repeats));
        }
        return points;
    }

    private Point measure(int size, int repeats) {
        Table table = generate(size);
        // pick a target id roughly in the middle so the scan has to walk far
        long targetId = size / 2L;
        String sql = "SELECT * FROM bench WHERE id = " + targetId;

        // ---- without index ----
        Database db1 = new Database();
        db1.put(table);
        double scanMs = time(db1, sql, repeats);

        // ---- with B-Tree index ----
        Database db2 = new Database();
        Table indexed = new Table("bench", table.columns, table.rows);
        indexed.addIndex("id", BTreeIndex.build("idx_id", "id", indexed.rows, 0));
        db2.put(indexed);
        double indexMs = time(db2, sql, repeats);

        return new Point(size, scanMs, indexMs);
    }

    private double time(Database db, String sql, int repeats) {
        Planner planner = new Planner(db);
        Executor executor = new Executor();
        Statement.Select select = (Statement.Select) new Parser(sql).parse();
        double best = Double.MAX_VALUE;
        for (int i = 0; i < repeats; i++) {
            long t0 = System.nanoTime();
            ResultSet rs = executor.execute(planner.plan(select));
            double ms = (System.nanoTime() - t0) / 1_000_000.0;
            // touch result so the JIT can't elide it
            if (rs.rowCount() < 0) throw new IllegalStateException();
            best = Math.min(best, ms);
        }
        return best;
    }

    private Table generate(int size) {
        List<Column> cols = new ArrayList<>();
        cols.add(new Column("bench", "id", DataType.INT));
        cols.add(new Column("bench", "name", DataType.VARCHAR));
        cols.add(new Column("bench", "value", DataType.FLOAT));
        Table table = new Table("bench", cols);
        Random rnd = new Random(42);
        for (int i = 0; i < size; i++) {
            table.addRow(new Object[]{ (long) i, "name_" + i, rnd.nextDouble() * 1000 });
        }
        return table;
    }
}
