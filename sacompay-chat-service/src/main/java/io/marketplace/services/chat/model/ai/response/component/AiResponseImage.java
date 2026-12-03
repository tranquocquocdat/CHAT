package io.marketplace.services.chat.model.ai.response.component;

import jakarta.validation.constraints.*;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;

import tools.jackson.databind.annotation.JsonNaming;
import tools.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record AiResponseImage(
        @NotNull @Pattern(regexp = "OK|TIMEOUT|ERROR|NOT_A_DOCUMENT") String status,
        @Nullable String description,
        @Nullable String qrStatus,
        @Nullable @Valid AiResponseQrTransfer qrTransfer) {}
