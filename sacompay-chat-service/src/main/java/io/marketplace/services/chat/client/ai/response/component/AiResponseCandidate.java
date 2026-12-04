package io.marketplace.services.chat.client.ai.response.component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.validation.constraints.*;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AiResponseCandidate<T>(
        @NotNull T value,
        @NotNull @Size(min = 1) String evidence,
        @NotNull @Pattern(regexp = "text|image") String from) {}
