// Cost runs: 10,000 known clients search, a tenth of them sending most of the traffic.
import { keyOf, pickClient } from './clients.js';
import { iterationTags, search, TEST } from './lib.js';
export { options } from './lib.js';

export default function run() {
  // the warm-up keeps off the first 5,000 clients: a window it opened for a client of load/tight.js would spoil that count
  const client = TEST === 'warmup' ? 5000 + Math.floor(Math.random() * 5000) : pickClient(Math.random());
  search(keyOf(client), iterationTags());
}
