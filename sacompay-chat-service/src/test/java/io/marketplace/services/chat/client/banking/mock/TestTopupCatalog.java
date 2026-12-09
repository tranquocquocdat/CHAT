package io.marketplace.services.chat.client.banking.mock;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.marketplace.services.chat.client.banking.response.TopupCatalog;
import io.marketplace.services.chat.common.constant.IntegrationContract;
import io.marketplace.services.chat.common.exception.BankingFailure;

import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.util.*;
import java.util.TreeSet;

/** Test-only banking settings fixture. */
public final class TestTopupCatalog {
    private TestTopupCatalog() {}

    public static TopupCatalog create() {
        try (InputStream stream =
                TestTopupCatalog.class.getResourceAsStream("/fixtures/topup-settings.json")) {
            return parse(new ObjectMapper().readValue(stream, Settings.class).data());
        } catch (Exception e) {
            throw new IllegalStateException("Missing top-up test settings", e);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Settings(List<Setting> data) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Setting(
            String dataKey, String status, Boolean isDeleted, Additional additionalData) {}

    private record Additional(
            @JsonProperty("TOPUP_PHONE_PACKAGE") String packages,
            @JsonProperty("TOPUP_PHONE_PACKAGE_DEFAULT") String defaultPackage,
            @JsonProperty("TOPUP_PHONE_FEE") String fee) {}

    public static TopupCatalog parse(tools.jackson.databind.JsonNode records) {
        if (records == null || !records.isArray()) {
            throw unavailable();
        }
        try {
            Setting[] settings = new ObjectMapper().treeToValue(records, Setting[].class);
            return parse(List.of(settings));
        } catch (RuntimeException e) {
            throw unavailable();
        }
    }

    private static TopupCatalog parse(List<Setting> records) {
        try {
            if (records == null) {
                throw unavailable();
            }
            for (Setting record : records) {
                if (!IntegrationContract.TOPUP_SETTING.equals(record.dataKey())
                        || !IntegrationContract.SETTING_ACTIVE.equals(record.status())
                        || record.isDeleted() == null
                        || record.isDeleted()) {
                    continue;
                }
                Additional additional = record.additionalData();
                TreeSet<Long> values = new TreeSet<Long>();
                for (String token : additional.packages().split("\\|", -1)) {
                    if (!token.strip().matches("[0-9]{1,12}")) {
                        throw unavailable();
                    }
                    long amount = Long.parseLong(token.strip());
                    if (amount <= 0) {
                        throw unavailable();
                    }
                    values.add(amount);
                }
                if (values.isEmpty()) {
                    throw unavailable();
                }
                String configuredDefault = Objects.toString(additional.defaultPackage(), "");
                Long selected =
                        configuredDefault.matches("[0-9]{1,12}")
                                ? Long.valueOf(configuredDefault)
                                : null;
                if (selected != null && !values.contains(selected)) {
                    selected = null;
                }
                String configuredFee = Objects.toString(additional.fee(), "");
                if (!configuredFee.matches("[0-9]{1,12}")) {
                    throw unavailable();
                }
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
