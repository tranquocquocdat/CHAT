package io.marketplace.services.chat.client.ai.response.component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.validation.constraints.NotBlank;

import lombok.Builder;

import org.jspecify.annotations.Nullable;

@JsonIgnoreProperties(ignoreUnknown = true)
@Builder
public record AiResponseBankEvidence(
        @NotBlank String source_type, @Nullable String source_id, @NotBlank String value) {}
