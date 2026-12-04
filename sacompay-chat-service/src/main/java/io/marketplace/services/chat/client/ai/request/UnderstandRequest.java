package io.marketplace.services.chat.client.ai.request;

import io.marketplace.services.chat.client.ai.request.component.AiRequestHistory;
import io.marketplace.services.chat.client.ai.request.component.AiRequestMessage;
import io.marketplace.services.chat.client.ai.request.component.AiRequestTaskState;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import lombok.Builder;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.List;

/** Request sent to Azure; nested payloads have their own typed records. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@com.fasterxml.jackson.annotation.JsonInclude(
        com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
@Builder
public record UnderstandRequest(
        @Min(1) @Max(1) int schemaVersion,
        @NotBlank String requestId,
        @NotBlank String turnId,
        @Nullable @Pattern(regexp = "vi|en") String language,
        @NotEmpty List<@NotBlank String> intentsEnabled,
        @NotNull @Valid AiRequestMessage message,
        @Nullable @Valid AiRequestTaskState taskState,
        @Nullable @Valid AiRequestHistory history) {}
