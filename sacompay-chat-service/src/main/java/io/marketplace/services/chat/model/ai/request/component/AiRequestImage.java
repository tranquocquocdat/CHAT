package io.marketplace.services.chat.model.ai.request.component;

import jakarta.validation.constraints.*;

import tools.jackson.databind.annotation.JsonNaming;
import tools.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record AiRequestImage(
        @NotBlank String imageId,
        @NotBlank String mediaType,
        @NotBlank @JsonInclude(JsonInclude.Include.NON_NULL) String dataBase64) {}
