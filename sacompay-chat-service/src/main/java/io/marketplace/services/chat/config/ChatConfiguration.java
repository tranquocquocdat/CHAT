package io.marketplace.services.chat.config;

import io.marketplace.services.chat.common.constant.ChatProtocol;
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
        @Positive Long turnTimeoutMs) {

    public ChatConfiguration {
        if (enabled == null) enabled = true;
        if (imageEnabled == null) imageEnabled = true;
        if (imageLimit == null) imageLimit = ChatProtocol.DEFAULT_IMAGE_LIMIT; // 2MB default
        if (turnTimeoutMs == null)
            turnTimeoutMs = ChatProtocol.DEFAULT_TURN_TIMEOUT_MS; // 17s default
    }

    public boolean isEnabled() {
        return Boolean.TRUE.equals(enabled);
    }

    public boolean isImageEnabled() {
        return Boolean.TRUE.equals(imageEnabled);
    }
}
