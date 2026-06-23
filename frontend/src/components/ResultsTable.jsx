import React from 'react';

export default function ResultsTable({ result }) {
  if (!result) {
    return <div className="empty">Run a query to see results.</div>;
  }
  if (result.kind === 'error') {
    return <div className="panel-pad err">✗ {result.error}</div>;
  }
  if (result.kind === 'message') {
    return <div className="panel-pad ok">✓ {result.message}</div>;
  }
  if (result.kind === 'explain') {
    return (
      <pre className="panel-pad" style={{ fontFamily: 'var(--mono)', fontSize: 12.5, lineHeight: 1.7, margin: 0, whiteSpace: 'pre', overflowX: 'auto' }}>
        {result.text}
      </pre>
    );
  }

  const { columns, rows } = result;
  if (!rows || rows.length === 0) {
    return <div className="empty">Query returned 0 rows.</div>;
  }

  return (
    <div className="table-scroll">
      <table className="results">
        <thead>
          <tr>
            {columns.map((c, i) => (
              <th key={i}>
                {c.name}
                <span className="th-type">{c.type}</span>
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row, r) => (
            <tr key={r}>
              {row.map((cell, i) => (
                <td key={i}>
                  {cell === null ? <span className="null-cell">NULL</span> : String(cell)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
