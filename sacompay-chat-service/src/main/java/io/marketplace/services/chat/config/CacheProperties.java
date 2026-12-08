package io.marketplace.services.chat.config;

import jakarta.validation.constraints.*;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@ConfigurationProperties("chat.cache")
@Validated
public record CacheProperties(
        boolean enabled,
        @NotBlank String keyPrefix,
        @NotNull @DurationMin(millis = 1) Duration l1Ttl,
        @NotNull @DurationMin(millis = 1) Duration l2Ttl,
        @Positive long maxEntries) {}
