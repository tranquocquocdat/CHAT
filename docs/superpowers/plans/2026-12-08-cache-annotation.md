# Cache annotation implementation

Approved: add TwoLevelCacheable(name,key,l1Ttl,l2Ttl) without applying it to real business methods. Reuse TwoLevelCacheService; disabled cache directly executes the method. YAML per-name TTL overrides annotation, which overrides global defaults. Key is SpEL evaluated from explicit method arguments (#p0/#a0 or parameter names); method return type drives typed deserialization. No abstract service or duplicate cache engine.

Implement Spring AOP advice, positive duration policy resolution, independent per-entry L1 expiry capped by L2 absolute expiry, proxy tests for generic DTO lists, Optional, disabled bypass, error propagation, key isolation and YAML priority. Same cache name requires one value schema and consistent TTL across callers. No client/query annotations, Redis Pub/Sub or distributed locks. Test with mocked L2; no real Redis integration claim.

Implemented and verified: 321 tests passed, 0 failures/errors/skips; Maven verify and format passed (.local/cache-annotation-complete.log), layout/error checks 8/8. Independent review found mixed-type key collision; fixed by passing raw key values to one shared encoding for load/evict, with regression coverage and follow-up review. Cache remains disabled/unapplied; no DB/Mobile changes. Read docs/cache-service.md for proxy, TTL and invalidation limitations.
