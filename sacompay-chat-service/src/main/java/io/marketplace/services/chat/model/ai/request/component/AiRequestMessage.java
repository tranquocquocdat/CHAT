package io.marketplace.services.chat.model.ai.request.component;

import jakarta.validation.constraints.*;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;

import tools.jackson.databind.annotation.JsonNaming;
import tools.jackson.databind.PropertyNamingStrategies;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record AiRequestMessage(@NotNull String text, @Nullable @Valid AiRequestImage image) {
    /** A message needs nonblank text or one new image. */
    @AssertTrue(message = "AI message requires text or image")
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isContentPresent() {
        return image != null || text != null && !text.isBlank();
    }
}
