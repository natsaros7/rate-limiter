// This system's traffic. Until the v1-measure story writes it, this asks for a path without a limit:
// it crosses the edge, the limiter and demo-api, which is enough to check the harness, and its numbers mean nothing.
import http from 'k6/http';
import { BASE, iterationTags } from './lib.js';
export { options } from './lib.js';

http.setResponseCallback(http.expectedStatuses(401)); // demo-api's fixed answer; anything else, such as a 502 from the edge, counts as failed

export default function run() {
  http.get(`${BASE}/status/401`, { tags: { ...iterationTags(), name: 'no-limit' } });
}
