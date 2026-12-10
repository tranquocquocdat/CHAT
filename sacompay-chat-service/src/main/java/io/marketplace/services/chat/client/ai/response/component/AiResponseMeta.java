package io.marketplace.services.chat.client.ai.response.component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.*;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AiResponseMeta(@JsonProperty("prompt_version") @NotBlank String promptVersion) {}
