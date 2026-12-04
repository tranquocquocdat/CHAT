package io.marketplace.services.chat.client.ai.request.component;

import com.fasterxml.jackson.annotation.JsonInclude;

import jakarta.validation.constraints.*;

import lombok.Builder;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Builder
public record AiRequestHistoryTurn(
        @NotNull @Pattern(regexp = "user|assistant") String role,
        @Nullable String text,
        @Nullable String imageId,
        @Nullable String draftSummary) {}
