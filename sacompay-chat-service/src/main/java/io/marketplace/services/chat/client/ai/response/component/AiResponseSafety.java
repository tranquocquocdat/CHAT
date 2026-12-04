package io.marketplace.services.chat.client.ai.response.component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.validation.constraints.*;

import org.jspecify.annotations.Nullable;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AiResponseSafety(
        boolean prompt_attack, @Nullable @Pattern(regexp = "text|image") String location) {}
