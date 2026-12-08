package io.marketplace.services.chat.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Map;

@ConfigurationProperties("chat.cache")
public record CachePolicyProperties(Map<String, Ttl> policies) {
    public CachePolicyProperties {
        policies = policies == null ? Map.of() : Map.copyOf(policies);
    }

    public record Ttl(Duration l1Ttl, Duration l2Ttl) {}
}
