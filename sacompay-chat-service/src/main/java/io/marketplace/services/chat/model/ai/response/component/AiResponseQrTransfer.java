package io.marketplace.services.chat.model.ai.response.component;

import jakarta.validation.constraints.*;
import org.jspecify.annotations.Nullable;

import tools.jackson.databind.annotation.JsonNaming;
import tools.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** QR result returned by Azure, never decoded or repaired by Chat. */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record AiResponseQrTransfer(
        @Nullable String bankBin,
        @Nullable String accountNo,
        @Nullable @Positive Long amount,
        @Nullable String reference) {}
