package vn.sacompay.chat.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import vn.sacompay.chat.topup.MobileTopupForm;
import vn.sacompay.chat.transfer.TransferDraft;
import vn.sacompay.chat.transfer.TransferForm;

class BusinessFormsTest {
    private final SourceAccount source = new SourceAccount("source-demo", "Demo account");
    private final Bank bank = new Bank("970436", "Vietcombank");

    @Test
    void transferChecksTheMergedDraftAndRequiresLookupNameOnlyAfterBankAndAccount() {
        var empty = TransferForm.from(TransferDraft.builder().build());
        assertThat(empty.missingFields())
                .containsExactly("bank", "account_no", "amount", "source_account");
        var draft =
                TransferDraft.builder()
                        .bank(bank)
                        .account("0012345678")
                        .sourceAccount(source)
                        .amount(500000L)
                        .build();
        var unresolved = TransferForm.from(draft);
        assertThat(unresolved.lookupFailed()).isTrue();
        assertThat(unresolved.missingFields()).containsExactly("beneficiary_name");
        draft.amount(null);
        assertThat(TransferForm.from(draft).missingFields())
                .containsExactly("beneficiary_name", "amount");
        draft.amount(500000L);
        draft.beneficiaryName("OFFICIAL NAME").reference("tien cho");
        assertThat(TransferForm.from(draft).missingFields()).isEmpty();
        draft.reference(null);
        assertThat(TransferForm.from(draft).missingFields()).isEmpty();
    }

    @Test
    void topupSeparatesPhoneProviderAmountAndSourceFromComputedFeeAndTotal() {
        var empty = new MobileTopupForm(null, null, null, null, null, 0, null);
        assertThat(empty.missingFields())
                .containsExactly("phone_number", "amount", "source_account");
        var unknownProvider =
                new MobileTopupForm(source, "0951234567", null, null, 50000L, 0, 50000L);
        assertThat(unknownProvider.missingFields()).containsExactly("provider_code");
        var complete =
                new MobileTopupForm(source, "0981234567", "VIETTEL", "Viettel", 50000L, 0, 50000L);
        assertThat(complete.missingFields()).isEmpty();
        // Completeness does not decide balance/limits; the processor still checks those.
        assertThat(complete.totalAmount()).isEqualTo(50000L);
    }
}
