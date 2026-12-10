package io.marketplace.services.chat.client.ai.response.component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotBlank;

import lombok.Builder;

import org.jspecify.annotations.Nullable;

@JsonIgnoreProperties(ignoreUnknown = true)
@Builder
public record AiResponseBankEvidence(
        @NotBlank @JsonProperty("source_type") String sourceType,
        @Nullable @JsonProperty("source_id") String sourceId,
        @NotBlank String value) {}
