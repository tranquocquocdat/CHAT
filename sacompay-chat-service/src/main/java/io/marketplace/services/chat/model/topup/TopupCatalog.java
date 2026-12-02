package io.marketplace.services.chat.model.topup;

import io.marketplace.services.chat.common.constant.DemoDefaults;
import io.marketplace.services.chat.common.constant.IntegrationContract;
import java.util.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

public record TopupCatalog(List<Long> amounts, Long defaultAmount, long fee, boolean fallback) {
    public TopupCatalog {
        amounts = List.copyOf(amounts);
    }

    public static TopupCatalog defaults() {
        return new TopupCatalog(
                DemoDefaults.TOPUP_AMOUNTS, DemoDefaults.TOPUP_DEFAULT_AMOUNT, 0, true);
    }

    public static TopupCatalog parse(JsonNode records) {
        try {
            if (records == null || !records.isArray()) return defaults();
            for (JsonNode record : records) {
                if (!IntegrationContract.TOPUP_SETTING.equals(record.path("dataKey").asText())
                        || !IntegrationContract.SETTING_ACTIVE.equals(
                                record.path("status").asText())
                        || !record.path("isDeleted").isBoolean()
                        || record.path("isDeleted").asBoolean()) continue;
                JsonNode additional = record.path("additionalData");
                var values = new TreeSet<Long>();
                for (String token :
                        additional
                                .path(IntegrationContract.TOPUP_PHONE_PACKAGE)
                                .asText()
                                .split("\\|", -1)) {
                    if (!token.strip().matches("[0-9]{1,12}")) return defaults();
                    long amount = Long.parseLong(token.strip());
                    if (amount <= 0) return defaults();
                    values.add(amount);
                }
                if (values.isEmpty()) return defaults();
                String configuredDefault =
                        additional.path(IntegrationContract.TOPUP_PHONE_PACKAGE_DEFAULT).asText();
                Long selected =
                        configuredDefault.matches("[0-9]{1,12}")
                                ? Long.valueOf(configuredDefault)
                                : null;
                if (selected != null && !values.contains(selected)) selected = null;
                String configuredFee =
                        additional.path(IntegrationContract.TOPUP_PHONE_FEE).asText("0");
                if (!configuredFee.matches("[0-9]{1,12}")) return defaults();
                return new TopupCatalog(
                        List.copyOf(values), selected, Long.parseLong(configuredFee), false);
            }
        } catch (RuntimeException ignored) {
            return defaults();
        }
        return defaults();
    }

    public static TopupCatalog demo() {
        try (var stream = TopupCatalog.class.getResourceAsStream("/fixtures/topup-settings.json")) {
            return parse(new ObjectMapper().readTree(stream).path("data"));
        } catch (Exception e) {
            throw new IllegalStateException("Missing topup demo settings", e);
        }
    }
}
