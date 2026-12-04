package io.marketplace.services.chat.client.ai.request.component;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.jspecify.annotations.Nullable;

import java.util.List;

@com.fasterxml.jackson.annotation.JsonInclude(
        com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
public record AiRequestHistory(
        @Nullable String summary, @Nullable List<@NotNull @Valid AiRequestHistoryTurn> turns) {}
