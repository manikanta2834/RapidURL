import http from 'k6/http';
import { check } from 'k6';

export const options = {
  vus: 50,
  duration: '20s',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<100'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

export function setup() {
  const email = `k6-${Date.now()}@example.com`;
  const regRes = http.post(
    `${BASE_URL}/api/v1/auth/register`,
    JSON.stringify({
      email,
      password: 'K6LoadTestPassword!1',
      displayName: 'K6 Runner',
    }),
    { headers: { 'Content-Type': 'application/json' } }
  );

  if (!check(regRes, { 'register 201': (r) => r.status === 201 })) {
    throw new Error(`Setup register failed: HTTP ${regRes.status}`);
  }
  const token = regRes.json('accessToken');

  const createRes = http.post(
    `${BASE_URL}/api/v1/urls`,
    JSON.stringify({ longUrl: 'https://github.com/manikanta2834/RapidURL', ttlDays: 7 }),
    {
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
    }
  );
  if (!check(createRes, { 'create owned 201': (r) => r.status === 201 })) {
    throw new Error(`Setup create failed: HTTP ${createRes.status}`);
  }
  const code = createRes.json('code');

  // Warm cache before measurement
  http.get(`${BASE_URL}/${code}`, { redirects: 0 });
  return { token, code };
}

export default function (data) {
  const roll = Math.random();
  if (roll < 0.8) {
    const res = http.get(`${BASE_URL}/${data.code}`, { redirects: 0 });
    check(res, { 'redirect 302': (r) => r.status === 302 });
  } else if (roll < 0.95) {
    const res = http.get(`${BASE_URL}/api/v1/urls/me`, {
      headers: { Authorization: `Bearer ${data.token}` },
    });
    check(res, { 'my links 200': (r) => r.status === 200 });
  } else {
    const res = http.get(`${BASE_URL}/api/v1/analytics/${data.code}`, {
      headers: { Authorization: `Bearer ${data.token}` },
    });
    check(res, { 'analytics 200': (r) => r.status === 200 });
  }
}
