import test from 'node:test';
import assert from 'node:assert/strict';
import { CLIENTS, keyOf, pickClient } from './clients.js';

test('keys cover exactly the demo range', () => {
  assert.equal(keyOf(0), 'demo-00001');
  assert.equal(keyOf(CLIENTS - 1), 'demo-10000');
});

test('the smallest and largest random numbers stay in range', () => {
  assert.equal(pickClient(0), 0);
  assert.equal(pickClient(1 - Number.EPSILON / 2), CLIENTS - 1);
});

test('a tenth of the clients sends most of the traffic, and the busiest stays far under the roomy limit', () => {
  const n = 200_000; const hits = new Array(CLIENTS).fill(0);
  for (let i = 0; i < n; i += 1) hits[pickClient((i + 0.5) / n)] += 1;
  const share = hits.slice(0, CLIENTS / 10).reduce((a, b) => a + b, 0) / n;
  assert.ok(share > 0.6 && share < 0.66, `top tenth has ${share}`);
  assert.ok((hits[0] / n) * 20_000 * 60 < 200_000, `busiest has ${hits[0] / n}`);
});
