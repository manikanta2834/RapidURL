import http from 'k6/http';
import { check } from 'k6';

export const options = {
  vus: 100,
  duration: '30s',
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

export function setup() {
  const codes = [];
  for (let i = 0; i < 10; i++) {
    const res = http.post(
      `${BASE_URL}/api/v1/urls`,
      JSON.stringify({ longUrl: `https://example.com/hot/${i}`, ttlDays: 7 }),
      { headers: { 'Content-Type': 'application/json' } }
    );
    codes.push(res.json('code'));
  }
  return { codes };
}

export default function (data) {
  // 90% reads, 10% writes
  if (Math.random() < 0.9) {
    const code = data.codes[Math.floor(Math.random() * data.codes.length)];
    const res = http.get(`${BASE_URL}/${code}`, { redirects: 0 });
    check(res, { 'redirect 302': (r) => r.status === 302 });
  } else {
    const res = http.post(
      `${BASE_URL}/api/v1/urls`,
      JSON.stringify({ longUrl: `https://example.com/mixed/${__VU}/${__ITER}`, ttlDays: 7 }),
      { headers: { 'Content-Type': 'application/json' } }
    );
    check(res, { 'created 201': (r) => r.status === 201 });
  }
}
