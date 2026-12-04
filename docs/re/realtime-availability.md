# RE: Real-Time Seat Availability Sync (`re/realtime-availability.md`)

## 1. Public Observation
- While browsing an interactive seat map during high demand, seats taken or released by other users update automatically on screen without manual page refresh (switching from Available blue/outlined to unavailable gray/amber).
- If a fan clicks a seat that just changed state elsewhere, the UI notifies them immediately rather than silently failing only at checkout.

## 2. Inferred Architecture & Protocol
- **Transport:** Spring WebSocket **STOMP over SockJS** mounted at `/ws`, public topic `/topic/showtimes/{showtimeId}/seats` (read-only availability stream; no sensitive user IDs broadcast in seat-map messages!).
- **Multi-Instance Fanout (`RealtimePublisher`):**
  - Instead of publishing only to in-memory local broker sessions (which breaks behind 2+ horizontal API replicas), `RealtimeOutboxDispatcher` relays committed rows from `realtime_outbox` onto **Redis Pub/Sub channel `seat-events`** (`RedisRealtimePublisher`).
  - Every API instance subscribes to `seat-events` and forwards messages to its locally connected STOMP clients via `SimpMessagingTemplate`.
- **Transactional Outbox + Batching (`100–250ms`):**
  - Every hold acquire, hold release, hold expiry, or purchase commits `realtime_outbox` rows **in the exact same PostgreSQL transaction** as `show_seats` / `showtime_ga_inventory` + `showtimes.availability_version++`.
  - A lightweight background poller/dispatcher reads `PENDING` outbox rows (`FOR UPDATE SKIP LOCKED`), batches events per `showtimeId` every `150ms`, publishes compact deltas `{ showtimeId, fromVersion, toVersion, events: [{ type: SEAT_LOCKED | SEAT_RELEASED | SEAT_BOOKED | GA_UPDATED, showSeatId, seatId, sectionId, gaRemaining }] }`, and marks rows `PUBLISHED`.
- **Gap Detection, Reconnect & Polling Fallback:**
  - Client tracks `lastSeenVersion`.
  - If an incoming STOMP delta has `fromVersion > lastSeenVersion + 1` (missed packet / reconnect gap), or upon WebSocket reconnect, the client fetches `GET /api/v1/showtimes/{showtimeId}/availability` (`{ version, seats[], gaSections[] }`) to reconcile cleanly.
  - If WebSocket/SockJS disconnects persistently, client switches to a clean 5-second polling fallback against `/availability` and shows a subtle `"Reconnecting..."` / `"Live"` connection indicator.

## 3. Security & Privacy Note
- Public STOMP deltas NEVER expose `userId` or `holdToken` of other fans—only `showSeatId`, `seatId`, `sectionId`, `status` (`AVAILABLE`, `LOCKED`, `BOOKED`), `gaRemaining`, and `version`. The client identifies its *own* held seats locally via its active hold response / `GET /seat-map`.

## 4. Verified vs Assumed
- **Verified (Public Engineering Literature):** Live seat availability leverages WebSockets / SSE fed asynchronously from persisted state updates so read browsers stay roughly 1s current without overloading transactional DB reads.
- **Assumed:** Batching deltas per showtime every `100–250ms` via transactional outbox + Redis Pub/Sub avoids STOMP message floods when 500 fans select seats in the same second, while monotonically increasing `version` prevents UI state drift on reconnect.
