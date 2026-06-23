import React from 'react';

const EXAMPLES = [
  {
    label: 'Filter + project',
    sql: "SELECT name, salary FROM employees\nWHERE salary > 100000\nORDER BY salary DESC;",
  },
  {
    label: 'Join + group + having',
    sql:
      "SELECT d.name, COUNT(*) AS headcount, AVG(e.salary) AS avg_salary\n" +
      "FROM employees e\n" +
      "JOIN departments d ON e.dept_id = d.id\n" +
      "WHERE e.salary > 50000\n" +
      "GROUP BY d.name\n" +
      "HAVING COUNT(*) > 3\n" +
      "ORDER BY AVG(e.salary) DESC;",
  },
  {
    label: 'EXPLAIN with index',
    sql: "EXPLAIN SELECT * FROM employees WHERE dept_id = 3;",
  },
  {
    label: 'LEFT JOIN',
    sql:
      "SELECT d.name, e.name AS employee\n" +
      "FROM departments d\n" +
      "LEFT JOIN employees e ON d.id = e.dept_id\n" +
      "ORDER BY d.name;",
  },
  {
    label: 'Aggregates',
    sql: "SELECT MIN(salary), MAX(salary), AVG(salary), COUNT(*)\nFROM employees;",
  },
];

export default function Sidebar({ tables, onPick }) {
  return (
    <aside className="sidebar">
      <h3>Schema</h3>
      {tables.length === 0 && <div className="hint">No tables loaded.</div>}
      {tables.map((t) => (
        <div className="table-card" key={t.name}>
          <div className="t-head">
            <span className="t-name">{t.name}</span>
            <span className="t-rows">{t.rows.toLocaleString()} rows</span>
          </div>
          <div style={{ marginTop: 6 }}>
            {t.columns.map((c) => (
              <div className="col-row" key={c.name}>
                <span className="c-name">
                  {c.name}
                  {c.indexed && <span className="idx-dot" title="indexed">●</span>}
                </span>
                <span className="type-tag">{c.type}</span>
              </div>
            ))}
          </div>
        </div>
      ))}

      <h3>Example queries</h3>
      {EXAMPLES.map((ex) => (
        <button className="example" key={ex.label} onClick={() => onPick(ex.sql)}>
          <div style={{ color: 'var(--accent)', marginBottom: 3 }}>{ex.label}</div>
          {ex.sql.split('\n')[0]}…
        </button>
      ))}
    </aside>
  );
}
