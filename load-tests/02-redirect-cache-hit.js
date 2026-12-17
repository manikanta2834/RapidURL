import http from 'k6/http';
import { check } from 'k6';

export const options = {
  vus: 100,
  duration: '30s',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<50'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

export function setup() {
  const res = http.post(
    `${BASE_URL}/api/v1/urls`,
    JSON.stringify({ longUrl: 'https://github.com/manikanta2834', ttlDays: 7 }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  const code = res.json('code');
  // Warm cache before measurement
  http.get(`${BASE_URL}/${code}`, { redirects: 0 });
  return { code };
}

export default function (data) {
  const res = http.get(`${BASE_URL}/${data.code}`, { redirects: 0 });
  check(res, {
    'status is 302': (r) => r.status === 302,
  });
}
