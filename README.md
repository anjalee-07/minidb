# MiniDB — a SQL query engine in Java

A from-scratch, in-memory SQL engine that mirrors how a real relational database works:
it **loads CSV files**, **parses SQL** with a hand-written recursive-descent parser, builds a
**logical plan**, runs a **rule-based optimizer** (predicate pushdown, join-algorithm selection,
index selection), and executes the plan with an **iterator-model (Volcano) engine** over
**B-Tree / Hash indexes**. A React dashboard visualizes the query plan tree and index benchmarks.

No frameworks, no external database — just raw CS. Java 17 standard library only on the backend.

```
┌──────────┐   SQL    ┌──────────┐   AST    ┌───────────┐  Logical   ┌────────────┐ Physical ┌──────────────┐
│  CSV /   │ ───────► │  Lexer + │ ───────► │  Planner  │ ─────────► │  Optimizer │ ───────► │  Iterator    │
│ in-memory│  string  │  Parser  │          │ (logical  │   plan     │ pushdown / │  plan    │  Executor    │
│  tables  │          │ (recur.  │          │  plan)    │            │ index pick │          │ open/next/   │
│          │          │ descent) │          │           │            │            │          │ close + meter│
└──────────┘          └──────────┘          └───────────┘            └────────────┘          └──────────────┘
      ▲                                                                                              │
      │                              B-Tree / Hash indexes ◄───────────────────────────────────────┘
      └──────────────────────────────────  ResultSet / EXPLAIN tree / JSON API  ──────────────► React UI
```

---

## Features

**SQL coverage**
- `SELECT` with column aliases (`AS`) and `SELECT *` / `t.*`
- `WHERE` with `AND` / `OR` / `NOT`, comparisons (`= != < > <= >=`), `IS [NOT] NULL`, arithmetic
- `JOIN` — `INNER` and `LEFT [OUTER]` with `ON` conditions; multi-way joins
- `GROUP BY`, `HAVING`, aggregates `COUNT` / `SUM` / `AVG` / `MIN` / `MAX` (incl. `COUNT(*)`)
- `ORDER BY` (`ASC` / `DESC`, multi-key), `LIMIT`
- `LOAD 'file.csv' AS name`, `CREATE INDEX name ON table(col) [USING HASH]`, `EXPLAIN`

**Storage** — CSV loader with automatic type inference (`INT`, `FLOAT`, `BOOLEAN`, `VARCHAR`),
quoted-field parsing, and SQL-style `NULL` handling.

**Query optimizer** (rule-based)
- **Predicate pushdown** — `WHERE` conjuncts are split and pushed to the table they reference
  (correctly *not* pushed onto the null-producing side of a `LEFT JOIN`).
- **Join-algorithm selection** — equi-joins become **hash joins** (O(n+m)); everything else
  falls back to **nested-loop**.
- **Index selection** — `col = literal` / range predicates on an indexed column become an
  **IndexScan**, with any leftover predicate kept as a residual filter.

**Execution** — every operator implements the iterator model (`open()` / `next()` / `close()`):
`TableScan`, `IndexScan`, `Filter`, `NestedLoopJoin`, `HashJoin`, `Sort` (in-memory), `HashAggregate`,
`Project`, `Limit`. Each is wrapped in a meter that records **row counts and timing per node** for `EXPLAIN`.

**Indexing** — `BTreeIndex` (ordered, backed by `TreeMap`, supports equality **and** range scans)
and `HashIndex` (O(1) equality, no range). The planner picks index vs. full scan automatically.

**Frontend** (React + Vite) — SQL editor, results grid, a **visual query-plan tree** (each node shows
operation + details + rows + ms, color-coded by operator), a **schema browser**, and an
**index-vs-table-scan benchmark chart** across 10K–500K-row datasets.

---

## Quick start

### Requirements
- **JDK 17+** (`java`, `javac` on PATH)
- **Node 18+** (only to build the React UI)

### 1. Build & test the engine
```powershell
.\build.ps1     # compiles src/main/java -> build/classes
.\test.ps1      # downloads JUnit (once) and runs 32 tests
```

### 2. Try the interactive shell
```powershell
.\run-repl.ps1
```
```sql
minidb> SELECT name, salary FROM employees WHERE salary > 100000 ORDER BY salary DESC LIMIT 5;
minidb> EXPLAIN SELECT * FROM employees WHERE dept_id = 3;
minidb> \tables
minidb> \quit
```

### 3. Run the web app
Build the frontend once, then start the server (it serves the built UI **and** the API on `:8080`):
```powershell
cd frontend; npm install; npm run build; cd ..
.\run-server.ps1
# open http://localhost:8080
```

**Live frontend development** (hot reload) — run the backend and Vite separately:
```powershell
.\run-server.ps1                 # terminal 1 — API on :8080
cd frontend; npm run dev         # terminal 2 — UI on :5173 (proxies /api to :8080)
```

---

## Sample session

```sql
LOAD 'employees.csv' AS employees;
LOAD 'departments.csv' AS departments;

CREATE INDEX idx_dept ON employees(dept_id);

SELECT d.name, COUNT(*), AVG(e.salary)
FROM employees e
JOIN departments d ON e.dept_id = d.id
WHERE e.salary > 50000
GROUP BY d.name
HAVING COUNT(*) > 5
ORDER BY AVG(e.salary) DESC
LIMIT 10;

EXPLAIN SELECT * FROM employees WHERE dept_id = 3;
```

`EXPLAIN` output (note the IndexScan chosen over a TableScan + Filter):
```
Project  [columns=id, name, dept_id, salary, hire_date, active]
└─ IndexScan  [table=employees, index=idx_dept (BTree), cond=dept_id = 3]
```

A join query's plan shows **predicate pushdown** in action — the `salary > 50000` filter is
pushed below the hash join, right on top of the `employees` scan:
```
Project
└─ Sort  [keys=AVG(e.salary) DESC]
   └─ Filter  [predicate=(COUNT(*) > 3)]        ← HAVING
      └─ HashAggregate  [groupBy=d.name, aggs=COUNT(*), AVG(e.salary)]
         └─ HashJoin [INNER]  [on=(e.dept_id = d.id)]
            ├─ Filter  [predicate=(e.salary > 50000)]   ← pushed below the join
            │  └─ TableScan  [table=employees e]
            └─ TableScan  [table=departments d]
```

---

## HTTP API
| Method | Path | Body / Query | Returns |
|--------|------|--------------|---------|
| `POST` | `/api/query` | `{"sql": "..."}` | result set + plan, or message, or EXPLAIN tree |
| `GET`  | `/api/tables` | — | loaded tables, columns, types, index flags |
| `GET`  | `/api/benchmark` | `?sizes=10000,50000,...` | TableScan vs IndexScan timings + speedup |

---

## Benchmark

`Benchmark.java` generates synthetic datasets and times a point lookup (`WHERE id = …`) with and
without a B-Tree index. Index lookups are O(log n) versus an O(n) sequential scan, so the speedup
grows with table size — typically **100×–600×** on point lookups at 100K rows (visualized in the
dashboard's Benchmark tab).

---

## Project layout
```
minidb/
├─ src/main/java/minidb/
│  ├─ storage/     CSV loader, tables, columns, type inference, value coercion
│  ├─ parser/      lexer, recursive-descent parser, AST (Expr / Statement)
│  ├─ planner/     logical plan nodes, planner, rule-based optimizer, EXPLAIN printer
│  ├─ execution/   iterator operators, evaluator, executor, result set
│  ├─ index/       Index interface, BTreeIndex, HashIndex
│  ├─ engine/      Engine (dispatch), REPL, Benchmark
│  └─ server/      dependency-free HTTP API (com.sun.net.httpserver) + JSON
├─ src/test/java/  JUnit 5 tests (engine, parser, index)
├─ frontend/       React + Vite dashboard (builds into ../web)
├─ data/           employees.csv, departments.csv
└─ *.ps1           build / test / run scripts
```

## Tests
32 JUnit 5 tests cover type inference, filters, `AND`/`OR` precedence, aggregates, inner/left/multi-way
joins, hash-vs-nested-loop equivalence, empty tables, `NULL` handling, index lookups & ranges,
index/scan result equivalence, predicate-pushdown placement, and parser errors.

---

## Résumé bullet
> **MiniDB — SQL Query Engine** · *Java, React, JUnit*
> - Built a SQL query engine in Java supporting `SELECT`, `JOIN`, `GROUP BY`, and aggregations with a
>   hand-written recursive-descent parser, iterator-model (Volcano) execution, and predicate-pushdown
>   query optimization.
> - Implemented B-Tree indexing with an index-aware query planner, achieving 100×+ speedups on
>   point-lookup queries over 100K+ row datasets versus full table scans.
> - Developed an `EXPLAIN` visualizer in React displaying query-plan trees with per-node execution
>   metrics, and benchmarked performance across 10K–500K-row datasets.
