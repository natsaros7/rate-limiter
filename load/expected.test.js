import test from 'node:test';
import assert from 'node:assert/strict';
import { maxAllowed, overshoot, seenFrom } from './expected.js';

const WINDOW = 60_000;

test('one request can use one window', () => {
  assert.equal(maxAllowed(10, WINDOW, 5_000, 5_000), 10);
});

test('a run ending just before the window end stays in one window', () => {
  assert.equal(maxAllowed(10, WINDOW, 5_000, 5_000 + WINDOW - 1), 10);
});

test('a request exactly at the window end starts the next window', () => {
  assert.equal(maxAllowed(10, WINDOW, 5_000, 5_000 + WINDOW), 20);
});

test('three full windows and a bit allow four', () => {
  assert.equal(maxAllowed(10, WINDOW, 0, 3 * WINDOW + 1), 40);
});

test('a bad limit, window or time order is refused, not turned into a number', () => {
  for (const args of [[0, WINDOW, 0, 0], [1.5, WINDOW, 0, 0], [10, 0, 0, 0], [10, WINDOW, 2, 1], [10, WINDOW, undefined, 1], [10, NaN, 0, 1]]) {
    assert.throws(() => maxAllowed(...args), RangeError, JSON.stringify(args));
  }
});

test('overshoot names the worst client and counts those over their maximum', () => {
  const seen = [
    { client: 'demo-00001', allowed: 30, first: 0, last: 2 * WINDOW },          // three windows, exactly at the maximum
    { client: 'demo-00002', allowed: 60, first: 0, last: 2 * WINDOW },          // twice the maximum
    { client: 'demo-00003', allowed: 11, first: 0, last: 1 },
  ];
  assert.deepEqual(overshoot(10, WINDOW, seen), {
    clients: 3, allowed: 101, clientsOver: 2, worst: { client: 'demo-00002', allowed: 60, max: 30, ratio: 2 },
  });
});

test('overshoot refuses an empty run, which would look like a perfect one', () => {
  assert.throws(() => overshoot(10, WINDOW, []), RangeError);
});

test('seenFrom reads k6 end-of-run metrics: a client without a 200 has none, a client without a request is left out', () => {
  const metrics = {
    at_7: { values: { value: 40, min: 5, max: 90 } },
    let_through_7: { values: { count: 12, rate: 1 } },
    at_9: { values: { value: 8, min: 8, max: 8 } },
    http_reqs: { values: { count: 13 } },
  };
  assert.deepEqual(seenFrom(metrics, [7, 8, 9], (i) => `client-${i}`), [
    { client: 'client-7', allowed: 12, first: 5, last: 90 },
    { client: 'client-9', allowed: 0, first: 8, last: 8 },
  ]);
});
