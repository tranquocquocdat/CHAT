package vn.sacompay.chat.coordination;

import vn.sacompay.chat.support.ApiException;
import vn.sacompay.chat.support.Json;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SessionLease {
    private record Hold(String owner, long expires) {}

    private final Map<String, Hold> local = new ConcurrentHashMap<>();
    private final StringRedisTemplate redis;
    private final boolean distributed;
    private final long duration;

    public SessionLease(
            StringRedisTemplate redis,
            @Value("${chat.lease:redis}") String kind,
            @Value("${chat.turn-timeout-ms}") long duration) {
        this.redis = redis;
        this.distributed = kind.equals("redis");
        this.duration = duration;
    }

    public String acquire(String chat) {
        String token = Json.id();
        String key = "sami:chat:lease:" + chat;
        if (distributed) {
            try {
                if (!Boolean.TRUE.equals(
                        redis.opsForValue().setIfAbsent(key, token, Duration.ofMillis(duration))))
                    throw ApiException.pending();
            } catch (ApiException e) {
                throw e;
            } catch (RuntimeException e) {
                throw new ApiException(
                        503, "COORDINATION_UNAVAILABLE", "Điều phối phiên tạm gián đoạn.", true);
            }
        } else {
            Hold selected =
                    local.compute(
                            key,
                            (k, old) ->
                                    old == null || old.expires < System.currentTimeMillis()
                                            ? new Hold(token, System.currentTimeMillis() + duration)
                                            : old);
            if (!selected.owner.equals(token)) throw ApiException.pending();
        }
        return token;
    }

    public void release(String chat, String token) {
        String key = "sami:chat:lease:" + chat;
        if (distributed) {
            try {
                redis.execute(
                        new DefaultRedisScript<>(
                                "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
                                Long.class),
                        List.of(key),
                        token);
            } catch (RuntimeException ignored) {
                /* expiry preserves safety; DB remains authoritative */
            }
        } else local.computeIfPresent(key, (k, hold) -> hold.owner.equals(token) ? null : hold);
    }
}
