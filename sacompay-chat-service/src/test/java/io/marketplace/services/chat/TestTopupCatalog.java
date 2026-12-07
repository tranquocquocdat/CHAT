package io.marketplace.services.chat;

import io.marketplace.services.chat.feature.topup.support.TopupCatalog;

import tools.jackson.databind.ObjectMapper;

/** Test-only banking settings fixture. */
public final class TestTopupCatalog {
    private TestTopupCatalog() {}

    public static TopupCatalog create() {
        try (var stream =
                TestTopupCatalog.class.getResourceAsStream("/fixtures/topup-settings.json")) {
            return TopupCatalog.parse(new ObjectMapper().readTree(stream).path("data"));
        } catch (Exception e) {
            throw new IllegalStateException("Missing top-up test settings", e);
        }
    }
}
