package io.marketplace.services.chat.client.ai.request.component;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record AiRequestMessage(@NotNull String text, @Nullable @Valid AiRequestImage image) {
    /** A message needs nonblank text or one new image. */
    @AssertTrue(message = "AI message requires text or image")
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isContentPresent() {
        return image != null || text != null && !text.isBlank();
    }
}
