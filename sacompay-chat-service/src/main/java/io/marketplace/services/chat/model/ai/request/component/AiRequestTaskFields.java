package io.marketplace.services.chat.model.ai.request.component;

import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;

import tools.jackson.databind.annotation.JsonNaming;
import tools.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AiRequestTaskFields(
        @Nullable @Valid AiRequestFieldState bank,
        @Nullable @Valid AiRequestFieldState accountNo,
        @Nullable @Valid AiRequestFieldState amount,
        @Nullable @Valid AiRequestFieldState reference,
        @Nullable @Valid AiRequestFieldState phoneNumber) {}
