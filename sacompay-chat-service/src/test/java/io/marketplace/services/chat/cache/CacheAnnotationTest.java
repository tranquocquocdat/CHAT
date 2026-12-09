package io.marketplace.services.chat.cache;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.marketplace.services.chat.client.cache.CacheStore;
import io.marketplace.services.chat.common.cache.TwoLevelCacheable;
import io.marketplace.services.chat.config.CacheConfiguration;
import io.marketplace.services.chat.service.cache.TwoLevelCacheService;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.util.AopTestUtils;

import tools.jackson.databind.ObjectMapper;

import java.util.*;

class CacheAnnotationTest {
    record Item(String value) {}

    public static class Reader {
        int calls;

        @TwoLevelCacheable(name = "typed-keys", key = "#p0")
        public String typedKey(Object key) {
            calls++;
            return key.getClass().getSimpleName() + ":" + key;
        }

        @TwoLevelCacheable(name = "items", key = "#p0", l1Ttl = "1s", l2Ttl = "10s")
        public List<Item> read(String owner) {
            calls++;
            return List.of(new Item(owner));
        }

        @TwoLevelCacheable(name = "optional", key = "#owner")
        public Optional<Item> optional(String owner) {
            calls++;
            return Optional.of(new Item(owner));
        }

        @TwoLevelCacheable(name = "failure", key = "#p0")
        public String failure(String owner) {
            throw new IllegalArgumentException("origin");
        }

        @TwoLevelCacheable(name = "empty", key = "#p0")
        public Optional<Item> empty(String owner) {
            calls++;
            return Optional.empty();
        }

        @TwoLevelCacheable(name = "checked", key = "#p0")
        public Item checked(String owner) throws java.io.IOException {
            throw new java.io.IOException("checked-origin");
        }
    }

    @Test
    void keysPreserveStringVersusNumberAndEvictionUsesTheSameValue() {
        context(true)
                .run(
                        ctx -> {
                            Reader reader = ctx.getBean(Reader.class);
                            assertThat(reader.typedKey("1")).isEqualTo("String:1");
                            assertThat(reader.typedKey(1)).isEqualTo("Integer:1");
                            assertThat(reader.typedKey("1")).isEqualTo("String:1");
                            assertThat(reader.typedKey(1)).isEqualTo("Integer:1");
                            assertThat(((Reader) AopTestUtils.getTargetObject(reader)).calls)
                                    .isEqualTo(2);
                            ctx.getBean(TwoLevelCacheService.class).evict("typed-keys", 1);
                            assertThat(reader.typedKey(1)).isEqualTo("Integer:1");
                            assertThat(reader.typedKey("1")).isEqualTo("String:1");
                            assertThat(((Reader) AopTestUtils.getTargetObject(reader)).calls)
                                    .isEqualTo(3);
                        });
    }

    ApplicationContextRunner context(boolean enabled) {
        return new ApplicationContextRunner()
                .withUserConfiguration(CacheConfiguration.class)
                .withBean(Json.class, () -> new Json(new ObjectMapper()))
                .withBean(CacheStore.class, () -> mock(CacheStore.class))
                .withBean(Reader.class)
                .withPropertyValues(
                        "chat.cache.enabled=" + enabled,
                        "chat.cache.key-prefix=test:v1",
                        "chat.cache.l1-ttl=5s",
                        "chat.cache.l2-ttl=30s",
                        "chat.cache.max-entries=100",
                        "chat.cache.policies.items.l2-ttl=20s");
    }

    @Test
    void annotationUsesTypedCacheAndYamlOverride() {
        context(true)
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed();
                            Reader reader = ctx.getBean(Reader.class);
                            assertThat(reader.read("a")).containsExactly(new Item("a"));
                            assertThat(reader.read("a")).containsExactly(new Item("a"));
                            assertThat(reader.read("b")).containsExactly(new Item("b"));
                            verify(ctx.getBean(CacheStore.class), times(2))
                                    .write(
                                            anyString(),
                                            anyString(),
                                            eq(java.time.Duration.ofSeconds(20)));
                            assertThat(reader.optional("a")).contains(new Item("a"));
                            assertThat(reader.optional("a")).contains(new Item("a"));
                            assertThat(((Reader) AopTestUtils.getTargetObject(reader)).calls)
                                    .isEqualTo(3);
                            assertThatThrownBy(() -> reader.failure("a"))
                                    .isInstanceOf(IllegalArgumentException.class)
                                    .hasMessage("origin");
                            assertThat(reader.empty("a")).isEmpty();
                            assertThat(reader.empty("a")).isEmpty();
                            assertThat(((Reader) AopTestUtils.getTargetObject(reader)).calls)
                                    .isEqualTo(5);
                            assertThatThrownBy(() -> reader.checked("a"))
                                    .isInstanceOf(java.io.IOException.class)
                                    .hasMessage("checked-origin");
                        });
    }

    @Test
    void disabledAnnotationBypassesKeyEvaluationAndCache() {
        context(false)
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed();
                            ctx.getBean(Reader.class).read(null);
                            ctx.getBean(Reader.class).read(null);
                            verifyNoInteractions(ctx.getBean(CacheStore.class));
                        });
    }
}
