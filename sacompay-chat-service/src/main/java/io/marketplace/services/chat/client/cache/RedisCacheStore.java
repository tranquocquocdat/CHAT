package io.marketplace.services.chat.client.cache;

import lombok.RequiredArgsConstructor;

import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

@RequiredArgsConstructor
public class RedisCacheStore implements CacheStore {
    private final StringRedisTemplate stringRedisTemplate;

    public String read(String key) {
        return stringRedisTemplate.opsForValue().get(key);
    }

    public void write(String key, String value, Duration ttl) {
        stringRedisTemplate.opsForValue().set(key, value, ttl);
    }

    public void delete(String key) {
        stringRedisTemplate.delete(key);
    }
}
