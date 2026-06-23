package minidb.engine;

import minidb.execution.Executor;
import minidb.execution.ResultSet;
import minidb.index.BTreeIndex;
import minidb.index.HashIndex;
import minidb.index.Index;
import minidb.parser.Parser;
import minidb.parser.ast.Statement;
import minidb.planner.Plan;
import minidb.planner.Planner;
import minidb.planner.PlanPrinter;
import minidb.storage.CsvLoader;
import minidb.storage.Database;
import minidb.storage.Table;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

/** The top-level engine: parses a statement, dispatches it, and returns a result. */
public class Engine {
    private final Database db = new Database();
    private final Planner planner;
    private final Executor executor = new Executor();
    private final Path baseDir;

    public Engine(Path baseDir) {
        this.baseDir = baseDir;
        this.planner = new Planner(db);
    }

    public Database database() {
        return db;
    }

    public Result execute(String sql) {
        Statement stmt = new Parser(sql).parse();
        if (stmt instanceof Statement.Load) {
            return doLoad((Statement.Load) stmt);
        }
        if (stmt instanceof Statement.CreateIndex) {
            return doCreateIndex((Statement.CreateIndex) stmt);
        }
        if (stmt instanceof Statement.Explain) {
            return doExplain((Statement.Explain) stmt);
        }
        if (stmt instanceof Statement.Select) {
            return doSelect((Statement.Select) stmt);
        }
        throw new IllegalStateException("Unsupported statement");
    }

    private Result doLoad(Statement.Load load) {
        Path path = Paths.get(load.path);
        if (!path.isAbsolute()) {
            path = baseDir.resolve(load.path);
        }
        try {
            Table table = CsvLoader.load(load.alias, path);
            db.put(table);
            return Result.message(String.format(
                "Loaded '%s' as %s (%d rows, %d columns)",
                load.path, load.alias, table.rowCount(), table.columns.size()));
        } catch (IOException e) {
            throw new RuntimeException("Failed to load " + path + ": " + e.getMessage(), e);
        }
    }

    private Result doCreateIndex(Statement.CreateIndex ci) {
        Table table = db.get(ci.table);
        int col = table.columnIndex(ci.column);
        if (col < 0) {
            throw new IllegalArgumentException("Unknown column " + ci.column + " on table " + ci.table);
        }
        long t0 = System.nanoTime();
        Index index = ci.hash
            ? HashIndex.build(ci.indexName, ci.column, table.rows, col)
            : BTreeIndex.build(ci.indexName, ci.column, table.rows, col);
        table.addIndex(ci.column, index);
        double ms = (System.nanoTime() - t0) / 1_000_000.0;
        return Result.message(String.format(
            "Created %s index '%s' on %s(%s) — %d entries in %.2fms",
            index.kind(), ci.indexName, ci.table, ci.column, index.size(), ms));
    }

    private Result doExplain(Statement.Explain explain) {
        Plan plan = planner.plan(explain.select);
        String text = PlanPrinter.toText(plan);
        return Result.explain(text, plan);
    }

    private Result doSelect(Statement.Select select) {
        Plan plan = planner.plan(select);
        ResultSet rs = executor.execute(plan);
        return Result.select(rs, plan);
    }
}
