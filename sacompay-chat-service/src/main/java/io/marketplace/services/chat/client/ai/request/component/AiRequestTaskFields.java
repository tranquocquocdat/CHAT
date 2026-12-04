package io.marketplace.services.chat.client.ai.request.component;

import com.fasterxml.jackson.annotation.JsonInclude;

import jakarta.validation.Valid;

import lombok.Builder;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Builder
public record AiRequestTaskFields(
        @Nullable @Valid AiRequestFieldState bank,
        @Nullable @Valid AiRequestFieldState accountNo,
        @Nullable @Valid AiRequestFieldState amount,
        @Nullable @Valid AiRequestFieldState reference,
        @Nullable @Valid AiRequestFieldState phoneNumber) {}
