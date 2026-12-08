# Two-level cache — proposal for review

Status: reusable service phase implemented only; broader business integration below remains a proposal.

Update: owner subsequently requested only the reusable service, no business integration. Implemented a disabled-by-default explicit getOrLoad/evict service with Caffeine and a Redis adapter. No client/query annotations, per-region policies, prewarm, cross-instance invalidation or query changes. Current scope/limitations: docs/cache-service.md. The broader stages below remain a proposal.

## Goal and choice

One cache abstraction for selected external-client reads and read-only database queries. Proposed L1 Caffeine per process, L2 Redis shared by Chat instances. Keep Spring's CacheManager/Cache APIs with one custom TwoLevelCache, rather than two independent cache managers or a new annotation/AOP framework. A CompositeCacheManager alone selects a cache manager, it does not implement layered get/load/backfill semantics.

Compared approaches: Redis alone is simpler but every hit costs network; L1 alone is fastest but per-instance; L1+L2 offers both, with bounded staleness and explicit invalidation. Choose L1+L2 for this request. No Hibernate second-level/query cache in v1.

## Read algorithm

1. Derive namespaced key from cache name + schema version + normalized explicit method arguments; include customerId for personal data and language only when response varies by language. Do not read customerId implicitly from worker ThreadLocal.
2. Return an unexpired L1 entry.
3. On L1 miss, read L2; when hit, repopulate L1 only until min(local TTL, entry expiresAt). L2 hit never extends original expiry.
4. On double miss, coalesce same-key loads within this JVM, call client/query once, then write immutable DTO snapshot to L2 and L1. Never cache exceptions/null results in v1. A legitimate empty list is cacheable.
5. Redis read/write timeout/unavailability is fail-open: use valid L1 or load origin. Propagate origin exceptions without inventing empty data. A failed Redis write must not trigger the origin loader a second time.

No distributed lock. Coalescing is per instance; concurrent misses across instances can issue multiple loads. This is accepted v1 behavior and separate from transaction idempotency.

## Candidate policies (starting values, configurable)

| Cache | Key scope | L1 TTL | L2 TTL | V1 decision |
|---|---|---|---|---|
| Saved beneficiaries | customerId | 15s | 60s | Enable on BeneClient-backed read facade |
| Bank directory | directory/version | 5m | 1h | Enable where the actual adapter exposes directory data |
| Topup catalog/denominations | catalog/version | 1m | 5m | Enable on BankingData catalog read |
| Provider directory | directory/version | 5m | 1h | Enable if upstream exposes a directory; no phone-by-phone cache |
| DB reference/read DTO queries | every filtering argument | 30s | 5m | Mechanism supported; enable on a named eligible query only after one is identified |
| Account list containing balances | customerId | — | — | Do not cache FundingAccountOption as currently defined |
| Source-account metadata without balances | customerId | 10s | 30s | Later, after upstream supplies a separate metadata DTO |

L1 maximumSize initially 1000 entries per configured cache; personal lists can consume substantial memory, so inspect payload sizes and tune before production. Redis memory/eviction policy is infrastructure configuration. Redis operation timeout initially 100ms and bounded pool/connection settings via YAML, measured against actual infrastructure.

Do not cache AI understand, request authentication/ownership decisions, Name Inquiry in v1, source balances, used/remaining limits, transaction-result lookup, current session/draft/version, PENDING turn state, sequence/timestamp allocation, locks or idempotency records. JPA entities/managed collections are never cache values.

The existing repository has four mutable chat tables. Its history, aiHistory, latestTimestamp, cursor anchor checks, replay and locking queries stay on DB in v1. The common cache supports DB-query loaders, but inventing a reference table/query merely to demonstrate caching is out of scope.

## Invalidation and refresh

- evict removes local L1 and L2, then publishes key invalidation so peers remove L1. Local single-flight invalidation marks an in-flight load so it cannot refill local cache after evict.
- Pub/Sub is best effort, not a consistency guarantee. A disconnected instance can retain L1 until its short TTL. Any data requiring immediate consistency must bypass this cache. In-flight writes on another instance can repopulate stale L2; v1 therefore uses short TTL and explicitly excludes authoritative state. Strong fencing/versioned keys require authoritative upstream revision/events and are a later design.
- DB writes invalidate only after successful transaction commit. Client writes invalidate only after upstream success. Writes performed outside Chat require upstream events or accept TTL staleness.
- No stale-while-revalidate/background prewarm in v1. A refresh operation bypasses both levels and replaces entries after successful origin load; failed refresh does not overwrite valid data.
- No automatic “refresh every cache on chat open”: it can multiply upstream traffic and should be measured separately.

## Interfaces and code ownership

Proposed minimal files:

```
config/CacheConfiguration.java
config/CacheProperties.java
common/cache/TwoLevelCacheManager.java
common/cache/TwoLevelCache.java
common/cache/CacheEntry.java
common/cache/CacheInvalidationListener.java
client/banking/CachedBankingReads.java
```

Use standard @Cacheable/@CacheEvict through Spring proxies on an explicit read facade. No self-invocation assumption; no catch-all interception of every repository/client. Client DTOs remain in client/banking/response. Query caching belongs on a query/read service returning records, not directly on modifying/locking repositories.

Typed values use a registered JavaType per cache name for List/record DTO serialization; no arbitrary Java class names from Redis, Java native serialization or Map payloads. L1 stores immutable snapshots, avoiding shared mutable generated OpenAPI models. Keys for personal data use a stable digest of canonical arguments rather than raw account/customer identifiers; logs expose cache name and timing, not keys/payloads/tokens.

Configuration sketch (proposal, not yet runtime):

```yaml
chat:
  cache:
    enabled: true
    key-prefix: sami:chat:dev:v1
    redis-timeout: 100ms
    defaults:
      l1-max-entries: 1000
    policies:
      beneficiaries:
        l1-ttl: 15s
        l2-ttl: 60s
      topup-catalog:
        l1-ttl: 1m
        l2-ttl: 5m
```

Connection credentials use existing deployment secrets/Spring Redis properties. Dependencies proposed: Spring Cache, Caffeine, Spring Data Redis, all aligned with Boot's BOM. No new Mobile API or DB migration.

## Implementation stages

1. Cache core + YAML policies + typed serialization: verify L1/L2/miss/backfill and exact expiry with fake clock.
2. Client reads: Bene and topup catalog first; bank/provider directories only where the actual client API supports them. Pin personal-key isolation, mutation isolation and upstream error propagation.
3. DB query integration: select an actual read-only reference query; demonstrate the same cache API without touching session/draft/turn consistency. If no eligible query exists, deliver the core query-loader test and defer production annotation.
4. Invalidation + Redis outage + concurrency: two-instance integration tests with real ephemeral Redis, lost Pub/Sub and expiry fallback, local in-flight evict; explicitly record accepted cross-instance stale-load race.
5. Measure origin-call reduction, L1/L2 hit rates, loader latency and whole Chat latency; build/format and regression tests. Do not promise fixed speedup: this cache does not reduce AI inference time.

## Acceptance

- L1 hit calls neither Redis nor origin; L2 hit calls no origin and backfills L1 without extending expiry.
- Same key is isolated by customer/environment/cache schema and includes all query arguments.
- Redis failures fall through within timeout; origin failures remain failures and are not cached.
- Concurrent same-key misses within one instance run one loader; no unbounded permanent lock map.
- Eviction propagates to active peers; missed messages are bounded by TTL as documented.
- Transaction rollback does not evict; successful commit does. Mutable return values do not mutate cached snapshots.
- Core read-only DB loader is covered; locking/history/idempotency queries remain uncached.
- Existing Mobile contract, persisted schema and draft decisions remain unchanged.

## Open decision

Owner should identify any specific DB read query to cache. In this repository the currently visible Chat queries are all deliberately excluded. Account caching also needs a metadata-only upstream DTO before enabling; the current accounts result includes balance.

## References

- https://docs.spring.io/spring-framework/reference/integration/cache/annotations.html
- https://docs.spring.io/spring-framework/reference/integration/cache/store-configuration.html
- https://github.com/ben-manes/caffeine/wiki/Eviction
