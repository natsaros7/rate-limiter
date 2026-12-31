// The most requests a correct fixed-window limiter may let through for one client. Plain JS: k6 and `node --test` both load it.
// A window starts at a request and the next one at a later request, at least one window length on.
// Times in ms: `first` when the client's first request was sent, `last` when its last answer arrived, so the bound never
// comes out too low because of the network.
export function maxAllowed(limit, window, first, last) {
  if (!(Number.isInteger(limit) && limit > 0 && window > 0 && last >= first)) {
    throw new RangeError(`maxAllowed(${limit}, ${window}, ${first}, ${last})`);
  }
  return limit * (Math.floor((last - first) / window) + 1);
}

// Compares every client's 200s with its maximum. `seen` is [{ client, allowed, first, last }]; ratio 1 means exactly the maximum.
export function overshoot(limit, window, seen) {
  if (seen.length === 0) throw new RangeError('no client was seen');
  const judged = seen.map(({ client, allowed, first, last }) => {
    const max = maxAllowed(limit, window, first, last);
    return { client, allowed, max, ratio: allowed / max };
  });
  return {
    clients: judged.length,
    allowed: judged.reduce((sum, c) => sum + c.allowed, 0),
    clientsOver: judged.filter((c) => c.allowed > c.max).length,
    worst: judged.reduce((a, b) => (b.ratio > a.ratio ? b : a)),
  };
}

// Each client's 200s and time span out of k6's end-of-run metrics: counter let_through_<i>, gauge at_<i> (load/tight.js).
export function seenFrom(metrics, indexes, nameOf) {
  return indexes.filter((i) => metrics[`at_${i}`]).map((i) => ({
    client: nameOf(i),
    allowed: metrics[`let_through_${i}`]?.values.count ?? 0,
    first: metrics[`at_${i}`].values.min,
    last: metrics[`at_${i}`].values.max,
  }));
}
