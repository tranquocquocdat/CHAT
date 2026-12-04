package io.marketplace.services.chat.client.ai.request.component;

import jakarta.validation.constraints.*;

public record AiRequestQuestionOption(
        @Min(1) int index, @NotNull String label, @NotNull String ref) {}
