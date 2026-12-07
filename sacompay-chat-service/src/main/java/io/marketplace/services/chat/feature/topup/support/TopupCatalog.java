package io.marketplace.services.chat.feature.topup.support;

import io.marketplace.services.chat.common.constant.IntegrationContract;
import io.marketplace.services.chat.common.exception.BankingFailure;

import lombok.Builder;

import tools.jackson.databind.JsonNode;

import java.util.*;

@Builder
public record TopupCatalog(List<Long> amounts, Long defaultAmount, long fee) {
    public TopupCatalog {
        amounts = List.copyOf(amounts);
    }

    public static TopupCatalog parse(JsonNode records) {
        try {
            if (records == null || !records.isArray()) throw unavailable();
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
                                .asString()
                                .split("\\|", -1)) {
                    if (!token.strip().matches("[0-9]{1,12}")) throw unavailable();
                    long amount = Long.parseLong(token.strip());
                    if (amount <= 0) throw unavailable();
                    values.add(amount);
                }
                if (values.isEmpty()) throw unavailable();
                String configuredDefault =
                        additional.path(IntegrationContract.TOPUP_PHONE_PACKAGE_DEFAULT).asText();
                Long selected =
                        configuredDefault.matches("[0-9]{1,12}")
                                ? Long.valueOf(configuredDefault)
                                : null;
                if (selected != null && !values.contains(selected)) selected = null;
                String configuredFee =
                        additional.path(IntegrationContract.TOPUP_PHONE_FEE).asText();
                if (!configuredFee.matches("[0-9]{1,12}")) throw unavailable();
                return TopupCatalog.builder()
                        .amounts(List.copyOf(values))
                        .defaultAmount(selected)
                        .fee(Long.parseLong(configuredFee))
                        .build();
            }
        } catch (RuntimeException ignored) {
            throw unavailable();
        }
        throw unavailable();
    }

    private static BankingFailure unavailable() {
        return new BankingFailure("Top-up settings are unavailable or invalid");
    }
}
