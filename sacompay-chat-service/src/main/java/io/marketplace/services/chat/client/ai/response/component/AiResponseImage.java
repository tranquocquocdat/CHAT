package io.marketplace.services.chat.client.ai.response.component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import lombok.Builder;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@Builder
public record AiResponseImage(
        @NotNull @Pattern(regexp = "OK|TIMEOUT|ERROR|NOT_A_DOCUMENT") String status,
        @Nullable String description,
        @Nullable String qrStatus,
        @Nullable @Valid AiResponseQrTransfer qrTransfer) {}
