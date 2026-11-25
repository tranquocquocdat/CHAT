package vn.sacompay.chat.transfer;

import vn.sacompay.chat.demo.Fixtures;

/** K1-K5 use explicitly fake, configurable policy values, never production bank limits. */
final class DraftPolicy {
    static String evaluate(String owner, TransferDraft draft, Fixtures fixtures) {
        draft.progress().policyCode(null).policyField(null);
        if (draft.bank() != null
                && draft.account() != null
                && fixtures.risky(draft.bankCode(), draft.account())) return "RISK";
        if (draft.amount() == null) return null;
        long amount = draft.amount();
        String code = null, field = "amount";
        if (amount < fixtures.minimumAmount()) code = "DEMO-MIN-AMOUNT";
        else if (amount > fixtures.perTransferLimit()
                || amount > fixtures.dailyLimit() - fixtures.dailyUsed(owner)) code = "TB-17";
        else if (draft.sourceAccount() != null) {
            var account = fixtures.source(owner, draft.sourceAccount().ref());
            if (account == null) {
                code = "DEMO-SOURCE-UNAVAILABLE";
                field = "source_account";
            } else if (amount > account.balance()) {
                code = "TB-18";
                field = "source_account";
            }
        }
        draft.progress().policyCode(code).policyField(code == null ? null : field);
        return code;
    }
}
