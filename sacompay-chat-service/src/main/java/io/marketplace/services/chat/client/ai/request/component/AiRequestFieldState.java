package io.marketplace.services.chat.client.ai.request.component;

import jakarta.validation.constraints.*;

public record AiRequestFieldState(@NotBlank String state) {}
