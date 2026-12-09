package io.marketplace.services.chat.service.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;

import io.marketplace.services.chat.client.cache.CacheStore;
import io.marketplace.services.chat.config.CacheProperties;
import io.marketplace.services.chat.utils.Hashing;

import lombok.extern.slf4j.Slf4j;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;

import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Slf4j
public final class TwoLevelCacheService {
    private static final int STRIPES = 64;

    public record Entry(long expiresAt, String payload) {}

    private record LocalEntry(Entry shared, long expiresAt) {}

    private record Policy(String type, Duration l1, Duration l2) {}

    private final CacheProperties cacheProperties;
    private final CacheStore store;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final Cache<String, LocalEntry> local;
    private final ConcurrentHashMap<String, Policy> policies = new ConcurrentHashMap<>();
    private final Object[] locks = new Object[STRIPES];

    public TwoLevelCacheService(
            CacheProperties cacheProperties,
            CacheStore store,
            ObjectMapper objectMapper,
            Clock clock) {
        this.cacheProperties = cacheProperties;
        this.store = store;
        this.objectMapper = objectMapper;
        this.clock = clock;
        local =
                Caffeine.newBuilder()
                        .maximumSize(cacheProperties.maxEntries())
                        .expireAfter(
                                new Expiry<String, LocalEntry>() {
                                    public long expireAfterCreate(
                                            String key, LocalEntry entry, long now) {
                                        return TimeUnit.MILLISECONDS.toNanos(
                                                Math.max(0, entry.expiresAt() - clock.millis()));
                                    }

                                    public long expireAfterUpdate(
                                            String key, LocalEntry entry, long now, long current) {
                                        return expireAfterCreate(key, entry, now);
                                    }

                                    public long expireAfterRead(
                                            String key, LocalEntry entry, long now, long current) {
                                        return current;
                                    }
                                })
                        .build();
        Arrays.setAll(locks, i -> new Object());
    }

    public <T> T getOrLoad(
            String name, Object scopeKey, TypeReference<T> type, Supplier<T> loader) {
        return getOrLoad(
                name,
                scopeKey,
                objectMapper.getTypeFactory().constructType(type.getType()),
                cacheProperties.l1Ttl(),
                cacheProperties.l2Ttl(),
                loader);
    }

    public <T> T getOrLoad(
            String name,
            Object scopeKey,
            JavaType type,
            Duration l1,
            Duration l2,
            Supplier<T> loader) {
        if (!cacheProperties.enabled()) {
            return loader.get();
        }
        if (l1.isNegative()
                || l1.isZero()
                || l1.toMillis() == 0
                || l2.isNegative()
                || l2.isZero()
                || l2.toMillis() == 0) {
            throw new IllegalArgumentException("Cache TTL must be at least one millisecond");
        }
        Policy policy = new Policy(type.toCanonical(), l1, l2);
        Policy existing = policies.putIfAbsent(name, policy);
        if (existing != null && !existing.equals(policy)) {
            throw new IllegalArgumentException(
                    "Use one schema and TTL policy per cache name: " + name);
        }
        String key = key(name, scopeKey);
        synchronized (lock(key)) {
            LocalEntry hit = local.getIfPresent(key);
            if (hit != null && hit.expiresAt() > clock.millis()) {
                return objectMapper.readValue(hit.shared().payload(), type);
            }
            local.invalidate(key);
            if (store != null) {
                try {
                    String stored = store.read(key);
                    if (stored != null) {
                        Entry entry = objectMapper.readValue(stored, Entry.class);
                        if (entry.expiresAt() > clock.millis()) {
                            T value = objectMapper.readValue(entry.payload(), type);
                            local.put(key, localEntry(entry, l1));
                            return value;
                        }
                    }
                } catch (RuntimeException error) {
                    log.debug("Cache L2 read unavailable: cache={}", name);
                }
            }
            T value = loader.get();
            if (value == null) {
                return null;
            }
            String payload = objectMapper.writeValueAsString(value);
            Entry entry = new Entry(clock.millis() + l2.toMillis(), payload);
            if (store != null) {
                try {
                    store.write(key, objectMapper.writeValueAsString(entry), l2);
                } catch (RuntimeException error) {
                    log.debug("Cache L2 write unavailable: cache={}", name);
                }
            }
            local.put(key, localEntry(entry, l1));
            return objectMapper.readValue(payload, type);
        }
    }

    private LocalEntry localEntry(Entry entry, Duration ttl) {
        return new LocalEntry(entry, Math.min(entry.expiresAt(), clock.millis() + ttl.toMillis()));
    }

    public void evict(String name, Object scopeKey) {
        if (!cacheProperties.enabled()) {
            return;
        }
        String key = key(name, scopeKey);
        synchronized (lock(key)) {
            local.invalidate(key);
            if (store != null) {
                try {
                    store.delete(key);
                } catch (RuntimeException error) {
                    log.debug("Cache L2 eviction unavailable: cache={}", name);
                }
            }
        }
    }

    private String key(String name, Object scopeKey) {
        return cacheProperties.keyPrefix()
                + ":"
                + Hashing.sha256(objectMapper.writeValueAsString(List.of(name, scopeKey)));
    }

    private Object lock(String key) {
        return locks[Math.floorMod(key.hashCode(), STRIPES)];
    }
}
