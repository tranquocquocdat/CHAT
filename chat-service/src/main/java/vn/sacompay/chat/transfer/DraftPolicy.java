package vn.sacompay.chat.transfer;

import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.support.Json;

import java.util.*;

/** K1-K5 use explicitly fake, configurable policy values, never bank production limits. */
final class DraftPolicy {
    static String evaluate(String owner, Map<String, Object> d, Fixtures fixtures) {
        d.remove("_policy_code");
        d.remove("_policy_field");
        d.put("source_options", fixtures.sources(owner));
        if (d.get("target_bank") != null
                && d.get("target_account") != null
                && fixtures.risky(
                        (String) Json.map(d.get("target_bank")).get("code"),
                        (String) d.get("target_account"))) return "RISK";
        if (!(d.get("amount") instanceof Number n)) return null;
        long amount = n.longValue();
        String code = null, field = "amount";
        if (amount < fixtures.minimumAmount()) code = "DEMO-MIN-AMOUNT";
        else if (amount > fixtures.perTransferLimit()
                || amount > fixtures.dailyLimit() - fixtures.dailyUsed(owner)) code = "TB-17";
        else if (d.get("source_account") instanceof Map<?, ?> source) {
            Map<String, Object> account =
                    fixtures.source(owner, Objects.toString(source.get("ref"), ""));
            if (account == null) {
                code = "DEMO-SOURCE-UNAVAILABLE";
                field = "source_account";
            } else if (amount > ((Number) account.get("balance")).longValue()) {
                code = "TB-18";
                field = "source_account";
            }
        }
        if (code != null) {
            d.put("_policy_code", code);
            d.put("_policy_field", field);
        }
        return code;
    }
}
