// Correctness run: how many requests got through, against the most a correct limiter may allow. Needs rule set `tight`.
// 200 clients share 1,000 req/s, so each sends about 300 requests per window, three times its limit and enough to fill two
// instances. 175 s hold three windows, and end before a fourth can start. Few clients, because each has metrics of its own.
import { Counter, Gauge } from 'k6/metrics';
import { keyOf } from './clients.js';
import { overshoot, seenFrom } from './expected.js';
import { iterationTags, search } from './lib.js';
export { options } from './lib.js';

const LIMIT = 100; // both as in load/rules-tight.yml; setup() checks them
const WINDOW_S = 60;
const INDEXES = Array.from({ length: 200 }, (_, i) => i); // demo-00001 to demo-00200, all on the pro plan
const letThrough = INDEXES.map((i) => new Counter(`let_through_${i}`));
const at = INDEXES.map((i) => new Gauge(`at_${i}`));

// the wrong rule set would give a wrong maximum. This key is none of the 200, so it takes nothing from them
export function setup() {
  const policy = search(keyOf(INDEXES.length)).headers['Ratelimit-Policy'];
  if (!policy || !policy.endsWith(`;q=${LIMIT};w=${WINDOW_S}`)) throw new Error(`not rule set tight, the policy is ${policy}`);
}

export default function run() {
  // at random: in a fixed order the edge's round robin could send a client to the same instance every time, which hides the flaw
  const i = Math.floor(Math.random() * INDEXES.length);
  at[i].add(Date.now());
  const res = search(keyOf(i), iterationTags());
  at[i].add(Date.now());
  if (res.status === 200) letThrough[i].add(1);
}

export function handleSummary({ metrics }) {
  const result = overshoot(LIMIT, WINDOW_S * 1000, seenFrom(metrics, INDEXES, keyOf));
  const json = JSON.stringify(result, null, 2);
  return { stdout: `${json}\n`, '/tmp/overshoot.json': json };
}
