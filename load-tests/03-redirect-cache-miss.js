import http from 'k6/http';
import { check } from 'k6';

export const options = {
  vus: 50,
  duration: '30s',
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

export default function () {
  // Unique non-existent codes force negative-cache miss on first hit
  const code = `miss_${__VU}_${__ITER}_${Date.now()}`;
  const res = http.get(`${BASE_URL}/${code}`, { redirects: 0 });
  check(res, {
    'status is 404': (r) => r.status === 404,
  });
}
