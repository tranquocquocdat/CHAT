package io.marketplace.services.chat.model.ai.response.component;

import jakarta.validation.constraints.*;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AiResponseCandidate<T>(
        @NotNull T value,
        @NotNull @Size(min = 1) String evidence,
        @NotNull @Pattern(regexp = "text|image") String from) {}
