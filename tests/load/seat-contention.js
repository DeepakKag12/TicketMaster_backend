import http from 'k6/http';
import { check, fail } from 'k6';
import { Counter } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080/api/v1';

const seatWins = new Counter('showpass_seat_hold_wins');
const seatConflicts = new Counter('showpass_seat_hold_conflicts');
const gaWins = new Counter('showpass_ga_hold_wins');

export const options = {
  scenarios: {
    hot_seat_stampede: {
      executor: 'shared-iterations',
      vus: 50,
      iterations: 10000,
      maxDuration: '3m',
      exec: 'stampedeHotSeat',
    },
    ga_oversell_guard: {
      executor: 'shared-iterations',
      vus: 25,
      iterations: 500,
      startTime: '25s',
      maxDuration: '3m',
      exec: 'gaOversellCheck',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.001'],
    showpass_seat_hold_wins: ['count==1'],
  },
};

export function setup() {
  const runId = Date.now();
  const tokens = [];

  // Register 50 distinct fan accounts (under RATE_LIMIT_MAX_REQUESTS=120/min) so each VU competes independently
  for (let i = 0; i < 50; i++) {
    const regRes = http.post(
      `${BASE_URL}/auth/register`,
      JSON.stringify({
        fullName: `Load Fan ${i}`,
        email: `k6.fan.${runId}.${i}@showpass.dev`,
        password: 'LoadTest@2026',
      }),
      { headers: { 'Content-Type': 'application/json' } },
    );
    if (regRes.status !== 201) {
      fail(`Setup register failed at ${i}: ${regRes.status} ${regRes.body}`);
    }
    tokens.push(regRes.json('accessToken'));
  }

  const eventsRes = http.get(`${BASE_URL}/events?limit=10`);
  const firstSlug = eventsRes.json('items.0.slug');
  const detailRes = http.get(`${BASE_URL}/events/${firstSlug}`);
  const showtimeId = detailRes.json('showtimesByVenue.0.showtimes.0.id');

  const mapRes = http.get(`${BASE_URL}/showtimes/${showtimeId}/seat-map`);
  const availableSeat = mapRes.json('seats').find((s) => s.status === 'AVAILABLE');
  const gaSection = mapRes
    .json('sections')
    .find((sec) => sec.kind === 'GENERAL_ADMISSION' && sec.gaRemaining > 0);

  return {
    tokens,
    showtimeId,
    hotSeatId: availableSeat.seatId,
    gaSectionId: gaSection ? gaSection.id : null,
  };
}

export function stampedeHotSeat(data) {
  const jwt = data.tokens[(__VU - 1) % data.tokens.length];
  const res = http.post(
    `${BASE_URL}/showtimes/${data.showtimeId}/holds`,
    JSON.stringify({ mode: 'MANUAL', seatIds: [data.hotSeatId] }),
    {
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${jwt}`,
        'Idempotency-Key': `k6-seat-${__VU}-${__ITER}-${Date.now()}`,
      },
      responseCallback: http.expectedStatuses(201, 409),
    },
  );

  if (res.status === 201) {
    seatWins.add(1);
  } else if (res.status === 409) {
    seatConflicts.add(1);
  }

  check(res, {
    'status is 201 or 409 (no 5xx)': (r) => r.status === 201 || r.status === 409,
  });
}

export function gaOversellCheck(data) {
  if (!data.gaSectionId) {
    return;
  }
  const jwt = data.tokens[(__VU - 1) % data.tokens.length];
  const res = http.post(
    `${BASE_URL}/showtimes/${data.showtimeId}/holds`,
    JSON.stringify({ mode: 'GENERAL_ADMISSION', sectionId: data.gaSectionId, quantity: 2 }),
    {
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${jwt}`,
        'Idempotency-Key': `k6-ga-${__VU}-${__ITER}-${Date.now()}`,
      },
      responseCallback: http.expectedStatuses(201, 409, 422),
    },
  );

  if (res.status === 201) {
    gaWins.add(1);
  }

  check(res, {
    'GA guarded cleanly (201/409/422)': (r) =>
      r.status === 201 || r.status === 409 || r.status === 422,
  });
}
