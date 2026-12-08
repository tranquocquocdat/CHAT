package io.marketplace.services.chat.config;

import io.marketplace.services.chat.client.cache.CacheStore;
import io.marketplace.services.chat.client.cache.RedisCacheStore;
import io.marketplace.services.chat.common.cache.TwoLevelCacheAspect;
import io.marketplace.services.chat.service.cache.TwoLevelCacheService;
import io.marketplace.services.chat.utils.Json;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Clock;

@Configuration
@EnableConfigurationProperties({CacheProperties.class, CachePolicyProperties.class})
@EnableAspectJAutoProxy(proxyTargetClass = true)
public class CacheConfiguration {
    @Bean
    @ConditionalOnProperty(name = "chat.cache.enabled", havingValue = "true")
    @ConditionalOnMissingBean(CacheStore.class)
    CacheStore cacheStore(StringRedisTemplate redis) {
        return new RedisCacheStore(redis);
    }

    @Bean
    TwoLevelCacheService twoLevelCacheService(
            CacheProperties settings, ObjectProvider<CacheStore> store, Json json) {
        return new TwoLevelCacheService(
                settings, store.getIfAvailable(), json.mapper, Clock.systemUTC());
    }

    @Bean
    TwoLevelCacheAspect twoLevelCacheAspect(
            TwoLevelCacheService cache,
            CacheProperties defaults,
            CachePolicyProperties policies,
            Json json,
            Environment environment) {
        return new TwoLevelCacheAspect(cache, defaults, policies, json, environment);
    }
}
