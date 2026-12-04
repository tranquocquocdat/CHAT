package io.marketplace.services.chat.client.ai.request.component;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record AiRequestLastQuestion(
        @NotNull List<@NotBlank String> askedFields,
        @NotNull String text,
        @NotNull List<@NotNull @Valid AiRequestQuestionOption> options) {}
