package io.marketplace.services.chat.config;

import io.marketplace.services.chat.common.constant.ChatProtocol;

import jakarta.validation.constraints.Positive;

import lombok.Builder;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Chat settings bound from YAML, with defaults for direct construction in tests. */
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
        if (imageLimit == null) imageLimit = ChatProtocol.DEFAULT_IMAGE_LIMIT;
        if (turnTimeoutMs == null) turnTimeoutMs = ChatProtocol.DEFAULT_TURN_TIMEOUT_MS;
    }

    public boolean isEnabled() {
        return Boolean.TRUE.equals(enabled);
    }

    public boolean isImageEnabled() {
        return Boolean.TRUE.equals(imageEnabled);
    }
}
