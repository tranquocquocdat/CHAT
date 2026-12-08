package io.marketplace.services.chat.client.cache;

import java.time.Duration;

public interface CacheStore {
    String read(String key);

    void write(String key, String value, Duration ttl);

    void delete(String key);
}
