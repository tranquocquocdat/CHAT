package vn.sacompay.chat.transfer;

import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.support.Json;

import java.util.*;

/** K1-K5 use explicitly fake, configurable policy values, never bank production limits. */
final class DraftPolicy {
    static String evaluate(String owner, TransferDraft d, Fixtures fixtures) {
        d.metadata().remove("_policy_code");
        d.metadata().remove("_policy_field");
        d.metadata().put("source_options", fixtures.sources(owner));
        if (d.bank() != null && d.account() != null && fixtures.risky(d.bankCode(), d.account()))
            return "RISK";
        if (d.amount() == null) return null;
        long amount = d.amount();
        String code = null, field = "amount";
        if (amount < fixtures.minimumAmount()) code = "DEMO-MIN-AMOUNT";
        else if (amount > fixtures.perTransferLimit()
                || amount > fixtures.dailyLimit() - fixtures.dailyUsed(owner)) code = "TB-17";
        else if (d.sourceAccount() instanceof Map<?, ?> source) {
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
            d.metadata().put("_policy_code", code);
            d.metadata().put("_policy_field", field);
        }
        return code;
    }
}
