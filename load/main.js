// This system's traffic. Until v1 there is no use case, so the skeleton asks for an unknown path:
// it crosses the edge and the service, which is enough to check the harness, and its numbers mean nothing.
import http from 'k6/http';
import { BASE, iterationTags } from './lib.js';
export { options } from './lib.js';

http.setResponseCallback(http.expectedStatuses(404)); // anything else, such as a 502 from the edge, counts as failed

export default function run() {
  http.get(`${BASE}/api/unknown`, { tags: { ...iterationTags(), name: 'unknown' } });
}
