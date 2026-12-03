package io.marketplace.services.chat.model.ai.response.component;

import jakarta.validation.constraints.*;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AiResponseMeta(@NotBlank String prompt_version) {}
