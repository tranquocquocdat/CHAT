package io.marketplace.services.chat.client.ai.request.component;

import jakarta.validation.constraints.*;

@com.fasterxml.jackson.annotation.JsonInclude(
        com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
public record AiRequestFieldState<T>(@NotBlank String state, T value, String source) {}
