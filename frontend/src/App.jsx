import React, { useEffect, useState, useCallback } from 'react';
import Sidebar from './components/Sidebar.jsx';
import ResultsTable from './components/ResultsTable.jsx';
import PlanTree from './components/PlanTree.jsx';
import BenchmarkChart from './components/BenchmarkChart.jsx';
import { runQuery, getTables, runBenchmark } from './api.js';

const DEFAULT_SQL =
  "SELECT d.name, COUNT(*) AS headcount, AVG(e.salary) AS avg_salary\n" +
  "FROM employees e\n" +
  "JOIN departments d ON e.dept_id = d.id\n" +
  "WHERE e.salary > 50000\n" +
  "GROUP BY d.name\n" +
  "HAVING COUNT(*) > 3\n" +
  "ORDER BY AVG(e.salary) DESC\n" +
  "LIMIT 10;";

export default function App() {
  const [sql, setSql] = useState(DEFAULT_SQL);
  const [result, setResult] = useState(null);
  const [plan, setPlan] = useState(null);
  const [tables, setTables] = useState([]);
  const [tab, setTab] = useState('results');
  const [running, setRunning] = useState(false);
  const [elapsed, setElapsed] = useState(null);
  const [status, setStatus] = useState(null);

  const [bench, setBench] = useState(null);
  const [benchLoading, setBenchLoading] = useState(false);

  const refreshTables = useCallback(async () => {
    try {
      const t = await getTables();
      setTables(t.tables || []);
    } catch {
      setStatus({ type: 'err', text: 'Cannot reach the MiniDB API on :8080. Is the Java server running?' });
    }
  }, []);

  useEffect(() => { refreshTables(); }, [refreshTables]);

  const execute = useCallback(async () => {
    setRunning(true);
    setStatus(null);
    const started = performance.now();
    try {
      const r = await runQuery(sql);
      setElapsed(Math.round((performance.now() - started) * 10) / 10);
      setResult(r);
      if (r.plan) {
        setPlan(r.plan);
        setTab(r.kind === 'explain' ? 'plan' : 'results');
      } else {
        setPlan(null);
        setTab('results');
      }
      if (r.kind === 'message' || r.kind === 'error') {
        // schema may have changed (LOAD / CREATE INDEX)
        refreshTables();
      }
      if (r.kind === 'error') setStatus({ type: 'err', text: r.error });
    } catch (e) {
      setStatus({ type: 'err', text: String(e) });
    } finally {
      setRunning(false);
    }
  }, [sql, refreshTables]);

  const onKeyDown = (e) => {
    if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') {
      e.preventDefault();
      execute();
    }
  };

  const doBenchmark = useCallback(async () => {
    setBenchLoading(true);
    try {
      const data = await runBenchmark([10000, 50000, 100000, 500000]);
      setBench(data);
    } catch (e) {
      setStatus({ type: 'err', text: String(e) });
    } finally {
      setBenchLoading(false);
    }
  }, []);

  const rowCount = result?.kind === 'result' ? result.rowCount : null;

  return (
    <div className="app">
      <header className="topbar">
        <div className="logo">M</div>
        <div className="brand">
          <h1>MiniDB</h1>
          <p>a SQL query engine in Java · parser · optimizer · iterator execution · B-Tree indexes</p>
        </div>
        <div className="spacer" />
        <span className="pill">engine <b>online</b></span>
        <span className="pill">{tables.length} tables</span>
      </header>

      <div className="body">
        <Sidebar tables={tables} onPick={(s) => setSql(s)} />

        <main className="main">
          <div className="editor-wrap">
            <div className="editor-head">
              <span className="dot r" /><span className="dot y" /><span className="dot g" />
              <span className="title">query.sql</span>
            </div>
            <textarea
              className="sql"
              value={sql}
              spellCheck={false}
              onChange={(e) => setSql(e.target.value)}
              onKeyDown={onKeyDown}
            />
            <div className="editor-foot">
              <button className="btn" onClick={execute} disabled={running}>
                {running ? <span className="spinner" /> : '▶ Run'}
              </button>
              <button
                className="btn ghost"
                onClick={() => { setSql((s) => (s.trim().toUpperCase().startsWith('EXPLAIN') ? s : 'EXPLAIN ' + s.trim())); }}
              >
                Prefix EXPLAIN
              </button>
              <span className="hint">⌘/Ctrl + Enter to run</span>
              <div className="spacer" />
              {elapsed !== null && <span className="hint">last run: {elapsed} ms</span>}
            </div>
          </div>

          {status && (
            <div className="statusbar" style={{ marginTop: 14, borderRadius: 10, border: '1px solid var(--border)' }}>
              <span className={status.type === 'err' ? 'err' : 'ok'}>
                {status.type === 'err' ? '✗ ' : '✓ '}{status.text}
              </span>
            </div>
          )}

          <div className="tabs">
            <button className={`tab ${tab === 'results' ? 'active' : ''}`} onClick={() => setTab('results')}>
              Results {rowCount !== null && <span className="badge">{rowCount}</span>}
            </button>
            <button className={`tab ${tab === 'plan' ? 'active' : ''}`} onClick={() => setTab('plan')}>
              Query Plan
            </button>
            <button className={`tab ${tab === 'benchmark' ? 'active' : ''}`} onClick={() => setTab('benchmark')}>
              Benchmark
            </button>
          </div>

          <div className="panel">
            {tab !== 'benchmark' && result?.kind === 'result' && (
              <div className="statusbar">
                <span><b>{result.rowCount}</b> rows</span>
                <span>engine time <b>{result.elapsedMs} ms</b></span>
                {result.truncated && <span className="err">display capped at 1000 rows</span>}
              </div>
            )}
            {tab === 'results' && <ResultsTable result={result} />}
            {tab === 'plan' && <PlanTree plan={plan} />}
            {tab === 'benchmark' && (
              <BenchmarkChart data={bench} loading={benchLoading} onRun={doBenchmark} />
            )}
          </div>
        </main>
      </div>
    </div>
  );
}
