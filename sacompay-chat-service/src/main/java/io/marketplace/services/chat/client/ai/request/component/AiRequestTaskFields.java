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
        @Nullable @Valid AiRequestFieldState<String> bank,
        @Nullable @Valid AiRequestFieldState<String> accountNo,
        @Nullable @Valid AiRequestFieldState<Long> amount,
        @Nullable @Valid AiRequestFieldState<String> reference,
        @Nullable @Valid AiRequestFieldState<String> phoneNumber) {}
