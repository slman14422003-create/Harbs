# Catalog sync (task 5)

Rules live in `data/sync/CatalogSyncPlanner.kt` (pure Kotlin, unit-tested in `CatalogSyncPlannerTest`).
- Public users hold a snapshot listener on `meta/catalog` (one tiny doc); a server-confirmed change triggers a sync. Admins keep their live collection listeners.
- No cache / forced refresh / legacy cache without `updated_at` baseline -> **full** sync (also records the max `updated_at`).
- Otherwise **delta**: herbs with `updated_at >= storedMax - 2 min` (overlap makes merge-by-id idempotent), then `count()` from the server must equal merged size, else full resync. This catches deletions and writes by old app versions that did not set `updated_at`.
- Same version and synced < 24 h ago -> nothing downloaded. Offline -> cached data stays.
- Concurrent requests are coalesced by `SingleFlightRunner` (one run + at most one follow-up).
- Every create/update/backup-restore/migration now writes `updated_at` (rules already allowed it). Categories and blends are small and are re-read in full on each non-trivial sync.
Cost: a typical edit costs the delta herbs + 1 count aggregate + categories + blends instead of the entire herb list.
