package io.marketplace.services.chat.model.ai.request.component;

import jakarta.validation.constraints.*;

public record AiRequestFieldState(@NotBlank String state) {}
