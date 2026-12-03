package io.marketplace.services.chat.model.ai.request.component;

import jakarta.validation.constraints.*;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;

import java.util.List;
import tools.jackson.databind.annotation.JsonNaming;
import tools.jackson.databind.PropertyNamingStrategies;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@com.fasterxml.jackson.annotation.JsonInclude(
        com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
public record AiRequestTaskState(
        @NotBlank String taskType,
        @Min(1) int draftVersion,
        @NotBlank String status,
        @NotBlank String phase,
        @Nullable @Valid AiRequestTaskFields fields,
        @Nullable List<@NotBlank String> missing,
        @Nullable @Valid AiRequestLastQuestion lastQuestion) {}
