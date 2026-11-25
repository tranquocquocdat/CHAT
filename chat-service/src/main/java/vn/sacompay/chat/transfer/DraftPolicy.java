package vn.sacompay.chat.transfer;

import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.support.DraftField;
import vn.sacompay.chat.support.NoticeCode;

/** K1-K5 use explicitly fake, configurable policy values, never production bank limits. */
final class DraftPolicy {
    static String evaluate(String owner, TransferDraft draft, Fixtures fixtures) {
        draft.progress().policyCode(null).policyField(null);
        if (draft.bank() != null
                && draft.account() != null
                && fixtures.risky(draft.bankCode(), draft.account())) return NoticeCode.RISK;
        if (draft.amount() == null) return null;
        long amount = draft.amount();
        String code = null, field = DraftField.AMOUNT;
        if (amount < fixtures.minimumAmount()) code = NoticeCode.DEMO_MIN_AMOUNT;
        else if (amount > fixtures.perTransferLimit()
                || amount > fixtures.dailyLimit() - fixtures.dailyUsed(owner))
            code = NoticeCode.TB_17;
        else if (draft.sourceAccount() != null) {
            var account = fixtures.source(owner, draft.sourceAccount().ref());
            if (account == null) {
                code = NoticeCode.DEMO_SOURCE_UNAVAILABLE;
                field = DraftField.SOURCE_ACCOUNT;
            } else if (amount > account.balance()) {
                code = NoticeCode.TB_18;
                field = DraftField.SOURCE_ACCOUNT;
            }
        }
        draft.progress().policyCode(code).policyField(code == null ? null : field);
        return code;
    }
}
