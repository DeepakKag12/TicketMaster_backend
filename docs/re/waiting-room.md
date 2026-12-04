# Reverse Engineering: Virtual Waiting Room

## 1. Publicly Observed Behavior (Verified)
- **Queue-it-style Pre-Sale & Drop Flow:** High-demand events route fans into a dedicated waiting room before granting access to the interactive seat map.
- **Live Position & ETA:** Once in the queue, fans see their numeric position (or "people ahead of you"), an approximate wait time, and a visual progress bar.
- **"Do Not Refresh" Guidance:** The UI explicitly instructs fans not to refresh or open multiple tabs/windows for the same queue, reassuring them that their place is preserved automatically and refreshing may hurt or reset their experience if session state is lost.
- **Batch Admission:** Rather than letting everyone into the seat map at once, fans are admitted in controlled waves/batches according to system capacity and remaining inventory.
- **Time-Limited Purchase Window:** Upon admission, the fan receives a short-lived admission pass/token (typically ~10 minutes) to enter the seat selection flow; if it expires unused, they must re-enter the queue.
- **Fairness Guarantees:** Public help docs describe FIFO ordering after the drop starts (or randomized pre-queue assignment at drop time) and one-spot-per-account/session enforcement.

## 2. Inferred Architecture & Assumptions (Assumed)
- **Redis Sorted Set (`ZSET`) Queue:** Storing `queue:room:{showtimeId}` as a Redis `ZSET` keyed by `userId` (or `queueEntryId`) with a monotonic sequence/timestamp score enables $O(\log N)$ enqueue, exact `ZRANK` position queries, and `ZPOPMIN` batch admission without hitting PostgreSQL during traffic spikes.
- **Signed Admission Pass:** Issuing a short-lived HMAC/JWT admission token bound to `(userId, showtimeId, exp)` lets seat-map and hold endpoints verify admission statelessly (`X-Queue-Admission-Token`) with a Redis revocation/one-time-use key (`queue:admitted:{showtimeId}:{userId}`) for replay protection.
- **Dual Delivery (STOMP + Polling):** A scheduled batch admitter pops $K$ users per interval, sets their Redis admission keys, and publishes position/admission events over STOMP (`/topic/queue/{showtimeId}` + `/user/queue/admission`) while a REST `GET /queue/status` fallback supports disconnected/polling clients.
- **Anti-Tab-Abuse Idempotency:** Joining the queue twice from the same authenticated user returns the existing `ZSCORE`/rank rather than creating duplicate spots.
