package io.marketplace.services.chat.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Provider-specific settings. Defaults and environment overrides live in application.yml. */
@ConfigurationProperties(prefix = "chat.ai")
@Validated
public record AiProperties(
        @NotNull Provider provider,
        @Positive long timeoutMs,
        @Valid @NotNull Azure azure,
        @Valid @NotNull Ollama ollama) {
    public enum Provider {
        AZURE,
        OLLAMA
    }

    public record Azure(@NotBlank String baseUrl, String key) {}

    public record Ollama(@NotBlank String baseUrl, @NotBlank String model) {}
}
