// The known clients k6 plays: demo-00001 to demo-10000, the range limiter-service ships with (application.yml).
export const CLIENTS = 10_000;

export function keyOf(index) {
  return `demo-${String(index + 1).padStart(5, '0')}`;
}

// u is uniform in [0, 1). The fifth power sends 63% of the traffic to a tenth of the clients and 16% to the busiest one.
export function pickClient(u) {
  return Math.min(CLIENTS - 1, Math.floor(CLIENTS * u ** 5));
}
