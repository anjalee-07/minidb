import React from 'react';

function fmtRows(n) {
  if (n >= 1_000_000) return `${n / 1_000_000}M`;
  if (n >= 1000) return `${n / 1000}K`;
  return `${n}`;
}

function LineChart({ points }) {
  const W = 660, H = 300, P = { t: 20, r: 20, b: 38, l: 52 };
  const innerW = W - P.l - P.r, innerH = H - P.t - P.b;
  const maxY = Math.max(...points.map((p) => p.tableScanMs), 0.01) * 1.1;
  const n = points.length;
  const x = (i) => P.l + (n === 1 ? innerW / 2 : (innerW * i) / (n - 1));
  const y = (v) => P.t + innerH - (innerH * v) / maxY;

  const line = (key) => points.map((p, i) => `${x(i)},${y(p[key])}`).join(' ');
  const ticks = 4;

  return (
    <svg viewBox={`0 0 ${W} ${H}`} width="100%" style={{ display: 'block' }}>
      {/* gridlines + y labels */}
      {Array.from({ length: ticks + 1 }).map((_, i) => {
        const v = (maxY * i) / ticks;
        const yy = y(v);
        return (
          <g key={i}>
            <line x1={P.l} x2={W - P.r} y1={yy} y2={yy} stroke="#232a3a" strokeWidth="1" />
            <text x={P.l - 8} y={yy + 4} fill="#8b93a7" fontSize="10" textAnchor="end">
              {v.toFixed(v < 1 ? 2 : 0)}
            </text>
          </g>
        );
      })}
      {/* x labels */}
      {points.map((p, i) => (
        <text key={i} x={x(i)} y={H - 12} fill="#8b93a7" fontSize="11" textAnchor="middle">
          {fmtRows(p.rows)}
        </text>
      ))}
      {/* table scan series */}
      <polyline points={line('tableScanMs')} fill="none" stroke="#fbbf24" strokeWidth="2.5" />
      {points.map((p, i) => (
        <circle key={i} cx={x(i)} cy={y(p.tableScanMs)} r="4" fill="#fbbf24" />
      ))}
      {/* index scan series */}
      <polyline points={line('indexScanMs')} fill="none" stroke="#34d399" strokeWidth="2.5" />
      {points.map((p, i) => (
        <circle key={i} cx={x(i)} cy={y(p.indexScanMs)} r="4" fill="#34d399" />
      ))}
      <text x={P.l} y={12} fill="#8b93a7" fontSize="10">ms (lower is better)</text>
    </svg>
  );
}

export default function BenchmarkChart({ data, loading, onRun }) {
  const points = data?.points || [];
  return (
    <div className="panel-pad">
      <div className="bench-head">
        <div>
          <h4 style={{ margin: 0 }}>Index vs. full table scan</h4>
          <div className="sub" style={{ color: 'var(--muted)', fontSize: 11 }}>
            Point-lookup latency on a B-Tree index compared to a sequential scan, across dataset sizes.
          </div>
        </div>
        <div className="spacer" />
        <button className="btn" onClick={onRun} disabled={loading}>
          {loading ? <span className="spinner" /> : 'Run benchmark'}
        </button>
      </div>

      {points.length === 0 && !loading && (
        <div className="empty">Click “Run benchmark” to generate datasets and time the queries.</div>
      )}
      {loading && <div className="empty"><span className="spinner" /> Generating 10K–500K row datasets…</div>}

      {points.length > 0 && (
        <div className="bench-grid">
          <div className="chart-card">
            <div className="legend">
              <span><i style={{ background: '#fbbf24' }} /> TableScan</span>
              <span><i style={{ background: '#34d399' }} /> IndexScan (B-Tree)</span>
            </div>
            <LineChart points={points} />
          </div>
          <div className="chart-card">
            <table className="bench-table">
              <thead>
                <tr>
                  <th>Rows</th>
                  <th>TableScan (ms)</th>
                  <th>IndexScan (ms)</th>
                  <th>Speedup</th>
                </tr>
              </thead>
              <tbody>
                {points.map((p) => (
                  <tr key={p.rows}>
                    <td>{p.rows.toLocaleString()}</td>
                    <td>{p.tableScanMs.toFixed(3)}</td>
                    <td>{p.indexScanMs.toFixed(3)}</td>
                    <td className="speedup-tag">{p.speedup.toFixed(1)}×</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
