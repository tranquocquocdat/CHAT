package io.marketplace.services.chat.model.ai.request.component;

import jakarta.validation.constraints.*;
import org.jspecify.annotations.Nullable;

import tools.jackson.databind.annotation.JsonNaming;
import tools.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AiRequestHistoryTurn(
        @NotNull @Pattern(regexp = "user|assistant") String role,
        @Nullable String text,
        @Nullable String imageId,
        @Nullable String draftSummary) {}
