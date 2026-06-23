// Thin client for the MiniDB HTTP API.
const BASE = '/api';

export async function runQuery(sql) {
  const res = await fetch(`${BASE}/query`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ sql }),
  });
  return res.json();
}

export async function getTables() {
  const res = await fetch(`${BASE}/tables`);
  return res.json();
}

export async function runBenchmark(sizes) {
  const q = sizes ? `?sizes=${sizes.join(',')}` : '';
  const res = await fetch(`${BASE}/benchmark${q}`);
  return res.json();
}
