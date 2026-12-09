package io.marketplace.services.chat.cache;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.marketplace.services.chat.client.cache.CacheStore;
import io.marketplace.services.chat.config.CacheProperties;
import io.marketplace.services.chat.service.cache.TwoLevelCacheService;

import org.junit.jupiter.api.Test;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.type.CollectionType;

import java.time.*;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

class TwoLevelCacheServiceTest {
    @Test
    void separateNamesUseIndependentLocalTtlsAndRejectConflictingPolicies() {
        CacheStore store = mock(CacheStore.class);
        Clock clock = mock(Clock.class);
        when(clock.millis()).thenReturn(1000L);
        ObjectMapper json = new ObjectMapper();
        TwoLevelCacheService cache = new TwoLevelCacheService(enabled, store, json, clock);
        CollectionType valueType =
                json.getTypeFactory().constructCollectionType(List.class, Item.class);
        AtomicInteger loads = new AtomicInteger();
        java.util.function.Supplier<List<Item>> loader =
                () -> {
                    loads.incrementAndGet();
                    return List.of(new Item("value"));
                };
        cache.getOrLoad(
                "short", "key", valueType, Duration.ofSeconds(1), Duration.ofSeconds(30), loader);
        cache.getOrLoad(
                "long", "key", valueType, Duration.ofSeconds(10), Duration.ofSeconds(30), loader);
        when(clock.millis()).thenReturn(3000L);
        cache.getOrLoad(
                "short", "key", valueType, Duration.ofSeconds(1), Duration.ofSeconds(30), loader);
        cache.getOrLoad(
                "long", "key", valueType, Duration.ofSeconds(10), Duration.ofSeconds(30), loader);
        assertThat(loads).hasValue(3);
        assertThatThrownBy(
                        () ->
                                cache.getOrLoad(
                                        "long",
                                        "key",
                                        valueType,
                                        Duration.ofSeconds(20),
                                        Duration.ofSeconds(30),
                                        loader))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void backfilledLocalEntryNeverExtendsTheSharedExpiry() {
        CacheStore store = mock(CacheStore.class);
        Clock clock = mock(Clock.class);
        when(clock.millis()).thenReturn(1000L);
        when(store.read(anyString()))
                .thenReturn("{\"expiresAt\":1100,\"payload\":\"[{\\\"name\\\":\\\"old\\\"}]\"}");
        TwoLevelCacheService cache =
                new TwoLevelCacheService(enabled, store, new ObjectMapper(), clock);
        assertThat(
                        cache.getOrLoad(
                                "catalog",
                                "one",
                                type,
                                () -> {
                                    throw new AssertionError();
                                }))
                .containsExactly(new Item("old"));
        when(clock.millis()).thenReturn(1200L);
        assertThat(cache.getOrLoad("catalog", "one", type, () -> List.of(new Item("fresh"))))
                .containsExactly(new Item("fresh"));
        verify(store, times(2)).read(anyString());
        verify(store, times(1)).write(anyString(), anyString(), any());
    }

    record Item(String name) {}

    final TypeReference<List<Item>> type = new TypeReference<>() {};
    final CacheProperties enabled =
            new CacheProperties(
                    true, "test:v1", Duration.ofSeconds(5), Duration.ofSeconds(30), 100);

    @Test
    void disabledBypassesBothLayersAndL1ReturnsDefensiveCopies() {
        CacheStore store = mock(CacheStore.class);
        TwoLevelCacheService disabled =
                new TwoLevelCacheService(
                        new CacheProperties(
                                false, "test", Duration.ofSeconds(5), Duration.ofSeconds(30), 100),
                        store,
                        new ObjectMapper(),
                        Clock.systemUTC());
        AtomicInteger calls = new AtomicInteger();
        disabled.getOrLoad(
                "catalog",
                "one",
                type,
                () -> {
                    calls.incrementAndGet();
                    return List.of(new Item("ok"));
                });
        disabled.getOrLoad(
                "catalog",
                "one",
                type,
                () -> {
                    calls.incrementAndGet();
                    return List.of(new Item("ok"));
                });
        assertThat(calls).hasValue(2);
        verifyNoInteractions(store);
        TwoLevelCacheService cache =
                new TwoLevelCacheService(enabled, store, new ObjectMapper(), Clock.systemUTC());
        List<Item> first =
                cache.getOrLoad("catalog", "one", type, () -> List.of(new Item("cached")));
        List<Item> second =
                cache.getOrLoad(
                        "catalog",
                        "one",
                        type,
                        () -> {
                            throw new AssertionError();
                        });
        assertThat(second).isEqualTo(first).isNotSameAs(first);
        verify(store, times(1)).read(anyString());
        cache.evict("catalog", "one");
        verify(store).delete(anyString());
    }

    @Test
    void l2HitBackfillsAndRedisFailureDoesNotHideLoaderFailureOrLoadTwice() {
        CacheStore store = mock(CacheStore.class);
        long expiry = Instant.now().plusSeconds(30).toEpochMilli();
        when(store.read(anyString()))
                .thenReturn(
                        "{\"expiresAt\":"
                                + expiry
                                + ",\"payload\":\"[{\\\"name\\\":\\\"shared\\\"}]\"}");
        TwoLevelCacheService cache =
                new TwoLevelCacheService(enabled, store, new ObjectMapper(), Clock.systemUTC());
        assertThat(
                        cache.getOrLoad(
                                "catalog",
                                "one",
                                type,
                                () -> {
                                    throw new AssertionError();
                                }))
                .containsExactly(new Item("shared"));
        cache.getOrLoad(
                "catalog",
                "one",
                type,
                () -> {
                    throw new AssertionError();
                });
        verify(store, times(1)).read(anyString());
        when(store.read(anyString())).thenThrow(new IllegalStateException("offline"));
        doThrow(new IllegalStateException("offline"))
                .when(store)
                .write(anyString(), anyString(), any());
        AtomicInteger calls = new AtomicInteger();
        cache.getOrLoad(
                "catalog",
                "two",
                type,
                () -> {
                    calls.incrementAndGet();
                    return List.of(new Item("origin"));
                });
        assertThat(calls).hasValue(1);
        assertThatThrownBy(
                        () ->
                                cache.getOrLoad(
                                        "catalog",
                                        "three",
                                        type,
                                        () -> {
                                            throw new IllegalArgumentException("origin");
                                        }))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("origin");
    }
}
