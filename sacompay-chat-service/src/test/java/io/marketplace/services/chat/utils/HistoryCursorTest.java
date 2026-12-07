package io.marketplace.services.chat.utils;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

class HistoryCursorTest {
    @Test
    void existingV2TokensRemainCompatible() {
        String token = "djI6Y2hhdDoxMjM6bWVzc2FnZQ";
        assertThat(HistoryCursor.decode(token, "chat"))
                .isEqualTo(new HistoryCursor.Position(123, "message"));
        assertThat(HistoryCursor.encode("chat", 123, "message")).isEqualTo(token);
    }

    @Test
    void malformedOrForeignTokensAreRejected() {
        for (String raw :
                new String[] {
                    "v1:chat:123:message",
                    "v2:other:123:message",
                    "v2:chat:-1:message",
                    "v2:chat:abc:message",
                    "v2:chat:123",
                    "v2:chat:123:message:extra"
                }) {
            String token =
                    Base64.getUrlEncoder()
                            .withoutPadding()
                            .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
            assertThatThrownBy(() -> HistoryCursor.decode(token, "chat"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> HistoryCursor.decode("***", "chat"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
