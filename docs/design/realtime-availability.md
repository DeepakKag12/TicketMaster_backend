# Design: Real-Time Availability Sync (`design/realtime-availability.md`)

## 1. Architecture Components
- **Transactional Outbox (`realtime_outbox` table in `V2__holds.sql`):**
  - Written in the same `@Transactional` boundary as `show_seats` / `showtime_ga_inventory` mutations (`RealtimeOutboxWriter`).
  - Columns: `id`, `showtime_id`, `show_version` (from `showtimes.availability_version`), `event_type` (`SEAT_LOCKED`, `SEAT_RELEASED`, `SEAT_BOOKED`, `GA_UPDATED`), `payload` (JSONB array of affected items), `status` (`PENDING`, `PUBLISHED`), `created_at`, `published_at`.
- **Port `RealtimePublisher` (`com.showpass.domain.port`):**
  - `void publishSeatDelta(SeatDeltaBatch batch)`
- **Outbox Batch Dispatcher (`RealtimeOutboxDispatcher`):**
  - Runs on a lightweight `150ms` scheduled loop (`@Scheduled(fixedDelay = 150)`), fetches pending rows (`ORDER BY show_version ASC FOR UPDATE SKIP LOCKED LIMIT 500`), groups by `showtime_id`, computes `[fromVersion, toVersion]` + deduplicated delta items, calls `RealtimePublisher.publishSeatDelta(...)`, and updates rows to `PUBLISHED`.
- **Multi-Instance Redis Pub/Sub Bridge (`RedisRealtimePublisher` + `RedisSeatEventSubscriber`):**
  - `RedisRealtimePublisher` publishes serialized `SeatDeltaBatch` JSON to Redis Pub/Sub topic `seat-events`.
  - Every API instance runs a `MessageListenerAdapter` on Redis `seat-events` that pushes received payloads to connected browser STOMP clients via `SimpMessagingTemplate.convertAndSend("/topic/showtimes/" + showtimeId + "/seats", batch)`.
- **WebSocket / STOMP Configuration (`WebSocketConfig`):**
  - STOMP endpoint `/ws` with SockJS enabled + CORS origin matching `APP_FRONTEND_BASE_URL`, simple broker `/topic`, application prefix `/app`.

## 2. Frontend Client Sync (`src/features/seatmap/hooks/use-seat-realtime.ts`)
- Connects using `@stomp/stompjs` Client (native WebSocket to `/ws/websocket` or SockJS fallback URL derived from `VITE_WS_BASE_URL`) subscribed to `/topic/showtimes/${showtimeId}/seats`.
- Applies delta patches smoothly to the TanStack Query seat-map cache (`queryClient.setQueryData`).
- Checks `delta.fromVersion > lastVersion + 1`: triggers background `GET /api/v1/showtimes/{showtimeId}/availability` resync.
- If a seat in the user's local draft tray becomes `LOCKED` or `BOOKED`, removes it from the tray and pushes a warning toast (`"Seat X was just held by another fan"`).
- Falls back to 5-second `/availability` polling whenever disconnected and displays connection status badge (`Live` vs `Reconnecting...`).

## 3. SOLID Checklist
- **S:** Outbox recording, batching dispatcher, Redis Pub/Sub fanout, and STOMP broker wiring are single-purpose classes.
- **O:** `RealtimePublisher` allows swapping Redis Pub/Sub for Kafka/RabbitMQ broker later without altering outbox or domain logic.
- **L:** Any `RealtimePublisher` honors ordered delta delivery per `showtimeId`.
- **I:** `RealtimePublisher` has a single focused `publishSeatDelta` method.
- **D:** `RealtimeOutboxDispatcher` depends on `RealtimePublisher` interface, never `StringRedisTemplate` or `SimpMessagingTemplate`.
