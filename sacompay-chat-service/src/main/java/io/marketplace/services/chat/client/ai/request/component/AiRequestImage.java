package io.marketplace.services.chat.client.ai.request.component;

import com.fasterxml.jackson.annotation.JsonInclude;

import jakarta.validation.constraints.*;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record AiRequestImage(
        @NotBlank String imageId,
        @NotBlank String mediaType,
        @NotBlank @JsonInclude(JsonInclude.Include.NON_NULL) String dataBase64) {}
