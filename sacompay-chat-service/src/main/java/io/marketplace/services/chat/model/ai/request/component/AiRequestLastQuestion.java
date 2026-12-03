package io.marketplace.services.chat.model.ai.request.component;

import jakarta.validation.constraints.*;
import jakarta.validation.Valid;

import java.util.List;
import tools.jackson.databind.annotation.JsonNaming;
import tools.jackson.databind.PropertyNamingStrategies;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record AiRequestLastQuestion(
        @NotNull List<@NotBlank String> askedFields,
        @NotNull String text,
        @NotNull List<@NotNull @Valid AiRequestQuestionOption> options) {}
