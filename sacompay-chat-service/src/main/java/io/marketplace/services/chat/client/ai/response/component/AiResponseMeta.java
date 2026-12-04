package io.marketplace.services.chat.client.ai.response.component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.validation.constraints.*;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AiResponseMeta(@NotBlank String prompt_version) {}
