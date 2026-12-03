package io.marketplace.services.chat.model.ai.response.component;

import jakarta.validation.constraints.*;
import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AiResponseSafety(
        boolean prompt_attack, @Nullable @Pattern(regexp = "text|image") String location) {}
