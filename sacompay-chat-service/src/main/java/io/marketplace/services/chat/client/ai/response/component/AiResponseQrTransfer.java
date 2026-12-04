package io.marketplace.services.chat.client.ai.response.component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.validation.constraints.*;

import lombok.Builder;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/** QR result returned by Azure, never decoded or repaired by Chat. */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@Builder
public record AiResponseQrTransfer(
        @Nullable String bankBin,
        @Nullable String accountNo,
        @Nullable @Positive Long amount,
        @Nullable String reference) {}
