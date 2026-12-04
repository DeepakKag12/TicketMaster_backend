import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  stages: [
    { duration: '10s', target: 100 },
    { duration: '20s', target: 300 },
    { duration: '10s', target: 0 },
  ],
  thresholds: {
    http_req_duration: ['p(95)<250'],
    http_req_failed: ['rate<0.05'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const SHOWTIME_ID = __ENV.SHOWTIME_ID || '';
const JWT = __ENV.JWT || '';

export default function () {
  if (!SHOWTIME_ID || !JWT) {
    throw new Error('Provide SHOWTIME_ID and JWT environment variables');
  }
  const headers = {
    Authorization: `Bearer ${JWT}`,
    'Content-Type': 'application/json',
  };

  const joinRes = http.post(`${BASE_URL}/api/v1/showtimes/${SHOWTIME_ID}/queue/join`, null, {
    headers,
  });
  check(joinRes, {
    'join 200 or 429': (r) => r.status === 200 || r.status === 429,
  });

  const statusRes = http.get(`${BASE_URL}/api/v1/showtimes/${SHOWTIME_ID}/queue/status`, {
    headers,
  });
  check(statusRes, {
    'status 200 or 429': (r) => r.status === 200 || r.status === 429,
  });

  sleep(1);
}
