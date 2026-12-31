// Cost runs: 10,000 known clients search, a tenth of them sending most of the traffic.
import { keyOf, pickClient } from './clients.js';
import { iterationTags, search } from './lib.js';
export { options } from './lib.js';

export default function run() {
  search(keyOf(pickClient(Math.random())), iterationTags());
}
