package vn.sacompay.chat.config;

import jakarta.validation.constraints.Positive;

import lombok.Builder;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Type-safe configuration properties for Chat Service. Replaces scattered @Value annotations with
 * centralized configuration.
 */
@ConfigurationProperties(prefix = "chat")
@Validated
@Builder
public record ChatConfiguration(
        Boolean enabled,
        Boolean imageEnabled,
        @Positive Integer imageLimit,
        @Positive Long turnTimeoutMs,
        @Positive Integer maxImageFailures) {

    public ChatConfiguration {
        if (enabled == null) enabled = true;
        if (imageEnabled == null) imageEnabled = true;
        if (imageLimit == null) imageLimit = 2097152; // 2MB default
        if (turnTimeoutMs == null) turnTimeoutMs = 17000L; // 17s default
        if (maxImageFailures == null) maxImageFailures = 3;
    }

    public boolean isEnabled() {
        return Boolean.TRUE.equals(enabled);
    }

    public boolean isImageEnabled() {
        return Boolean.TRUE.equals(imageEnabled);
    }
}
