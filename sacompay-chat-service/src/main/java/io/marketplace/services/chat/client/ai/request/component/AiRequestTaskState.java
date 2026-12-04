package io.marketplace.services.chat.client.ai.request.component;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import lombok.Builder;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@com.fasterxml.jackson.annotation.JsonInclude(
        com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
@Builder
public record AiRequestTaskState(
        @NotBlank String taskType,
        @Min(1) int draftVersion,
        @NotBlank String status,
        @NotBlank String phase,
        @Nullable @Valid AiRequestTaskFields fields,
        @Nullable List<@NotBlank String> missing,
        @Nullable @Valid AiRequestLastQuestion lastQuestion) {}
