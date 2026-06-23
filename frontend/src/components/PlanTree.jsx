import React from 'react';

const COLORS = {
  index: 'var(--green)',
  scan: 'var(--amber)',
  join: 'var(--accent)',
  agg: 'var(--accent-2)',
  other: '#5b6478',
};

function categorize(label) {
  if (label.startsWith('IndexScan')) return 'index';
  if (label.startsWith('TableScan')) return 'scan';
  if (label.includes('Join')) return 'join';
  if (label.includes('Aggregate')) return 'agg';
  return 'other';
}

function PlanNode({ node }) {
  const cat = categorize(node.label);
  const details = node.details || {};
  return (
    <div className="tnode">
      <div className={`opcard ${cat}`}>
        <div className="op-label">
          <span className="op-ic" style={{ background: COLORS[cat] }} />
          {node.label}
        </div>
        {Object.entries(details).map(([k, v]) => (
          <div className="op-detail" key={k}>
            <span className="k">{k}:</span> {v}
          </div>
        ))}
        <div className="op-stats">
          <span className="rows">{node.rows >= 0 ? `${node.rows.toLocaleString()} rows` : '— rows'}</span>
          {node.ms >= 0 && <span>{node.ms} ms</span>}
        </div>
      </div>
      {node.children && node.children.length > 0 && (
        <div className="tchildren">
          {node.children.map((c, i) => (
            <div className="tchild" key={i}>
              <PlanNode node={c} />
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

export default function PlanTree({ plan }) {
  if (!plan) {
    return <div className="empty">Run a query (or EXPLAIN) to see its execution plan.</div>;
  }
  return (
    <div className="tree">
      <PlanNode node={plan} />
    </div>
  );
}
