package io.marketplace.services.chat.client.ai.response.component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.*;

import org.jspecify.annotations.Nullable;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AiResponseSafety(
        @JsonProperty("prompt_attack") boolean promptAttack,
        @Nullable @Pattern(regexp = "text|image") String location) {}
