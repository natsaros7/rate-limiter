// The load harness, the same in every stage: one open-arrival scenario per TEST and the knee threshold.
// Also the one request every script sends. Run through scripts/load.sh.
import http from 'k6/http';
import exec from 'k6/execution';
import { Counter, Gauge } from 'k6/metrics';

export const BASE = __ENV.BASE_URL || 'http://edge:80';
const SCALE = Number(__ENV.K6_SCALE || 1);
export const TEST = __ENV.TEST || 'load';
const KNEE = `p(${(__ENV.KNEE_STAT || 'p99').slice(1)})<${__ENV.KNEE_MS || 300}`;
const targetRps = new Gauge('target_rps'); // the overview dashboard draws this as the target line

// open arrival model. maxVUs is bounded (~370 KB per VU, k6 gets 2 GiB) so k6 is not OOM-killed: when it is
// reached k6 reports dropped_iterations, which marks the run invalid.
const pool = { preAllocatedVUs: 1000, maxVUs: 2000, timeUnit: '1s' };

// [[rate, seconds], ...] as flat steps (1 s ramp between them); rateAt(elapsed) feeds the target_rps gauge and the step tag
function steps(list) {
  const stages = []; const edges = []; let t = 0;
  list.forEach(([rate, sec]) => {
    const d = Math.max(2, Math.round(sec * SCALE));
    stages.push({ target: rate, duration: '1s' }, { target: rate, duration: `${d - 1}s` });
    t += d; edges.push([t, rate]);
  });
  return {
    scenario: { executor: 'ramping-arrival-rate', startRate: list[0][0], stages, ...pool },
    rateAt: (e) => (edges.find(([end]) => e < end) || edges[edges.length - 1])[1],
  };
}

let p;
const thresholds = {};
if (TEST === 'load') p = steps([[Number(__ENV.TARGET_RPS || 500), 180]]);
else if (TEST === 'stress') p = steps([200, 500, 1000, 2000, 4000, 8000].map((r) => [r, 60]));
else if (TEST === 'spike') p = steps([[200, 60], [2000, 30], [200, 120]]);
else if (TEST === 'soak') p = steps([[300, 1800]]);
else if (TEST === 'warmup') p = steps([[500, 30]]);
else if (TEST === 'tight') p = steps([[1000, 175]]); // load/tight.js explains both numbers
else if (TEST === 'breakpoint') {
  const d = Math.max(2, Math.round(600 * SCALE));
  p = {
    scenario: { executor: 'ramping-arrival-rate', startRate: 100, stages: [{ target: 20000, duration: `${d}s` }], ...pool },
    rateAt: (e) => 100 + (19900 * e) / d,
  };
  // cumulative over the run, so the abort comes later than the true knee: the Prometheus time series locate the knee
  thresholds.http_req_duration = [{ threshold: KNEE, abortOnFail: true, delayAbortEval: '10s' }];
  thresholds.http_req_failed = [{ threshold: 'rate<0.01', abortOnFail: true, delayAbortEval: '10s' }];
} else throw new Error(`unknown TEST ${TEST}`);

export const options = {
  scenarios: { [TEST]: p.scenario },
  thresholds,
  // no `url` system tag: every id in a path would be its own series, which costs k6 CPU and memory. Tag requests with `name`.
  systemTags: ['status', 'method', 'name', 'expected_response', 'scenario', 'error_code'],
  discardResponseBodies: true,
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

// call once per iteration: records the target rate and returns the tags for its requests
export function iterationTags() {
  const rate = p.rateAt((Date.now() - exec.scenario.startTime) / 1000);
  targetRps.add(rate);
  return TEST === 'stress' ? { step: String(rate) } : {}; // per-step series; a tag on the ramp would be one series per rate
}

const letThrough = new Counter('let_through');
const refused = new Counter('refused');
const unchecked = new Counter('unchecked');
http.setResponseCallback(http.expectedStatuses(200, 429)); // a refusal is a correct answer; anything else counts as failed

// one search as this client; no tag names the client, because 10,000 series would cost k6 its memory
export function search(key, tags = {}) {
  const res = http.get(`${BASE}/api/search`, { headers: { 'X-Api-Key': key }, tags: { ...tags, name: 'search' } });
  if (res.status === 429) refused.add(1);
  if (res.status === 200) {
    letThrough.add(1);
    // the edge lets a search pass when the check fails, and only the missing header shows it
    if (!res.headers['Ratelimit-Policy']) unchecked.add(1);
  }
  return res;
}
