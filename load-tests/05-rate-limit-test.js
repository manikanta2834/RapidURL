import http from 'k6/http';
import { check } from 'k6';

export const options = {
  vus: 10,
  iterations: 60,
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

export default function () {
  const res = http.post(
    `${BASE_URL}/api/v1/urls`,
    JSON.stringify({ longUrl: `https://example.com/rl/${__VU}/${__ITER}`, ttlDays: 1 }),
    { headers: { 'Content-Type': 'application/json' } }
  );

  check(res, {
    'created or rate-limited': (r) => r.status === 201 || r.status === 429,
    '429 includes Retry-After': (r) => r.status !== 429 || r.headers['Retry-After'] !== undefined,
  });
}
