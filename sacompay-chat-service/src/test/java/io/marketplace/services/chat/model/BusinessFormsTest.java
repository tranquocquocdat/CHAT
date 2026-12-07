package io.marketplace.services.chat.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.marketplace.services.chat.feature.topup.TopupForm;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.feature.transfer.TransferForm;
import io.marketplace.services.chat.model.banking.BankInfo;
import io.marketplace.services.chat.model.banking.FundingAccount;

import org.junit.jupiter.api.Test;

class BusinessFormsTest {
    private final FundingAccount source = new FundingAccount("source-demo", "Demo account");
    private final BankInfo bank = new BankInfo("970436", "Vietcombank");

    @Test
    void transferChecksTheMergedDraftAndRequiresLookupNameOnlyAfterBankAndAccount() {
        var empty = TransferForm.from(TransferDraftState.builder().build());
        assertThat(empty.missingFields())
                .containsExactly("bank", "account_no", "amount", "source_account");
        var draft =
                TransferDraftState.builder()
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
        var empty = new TopupForm(null, null, null, null, null, 0, null);
        assertThat(empty.missingFields())
                .containsExactly("phone_number", "amount", "source_account");
        var unknownProvider = new TopupForm(source, "0951234567", null, null, 50000L, 0, 50000L);
        assertThat(unknownProvider.missingFields()).containsExactly("provider_code");
        var complete = new TopupForm(source, "0981234567", "VIETTEL", "Viettel", 50000L, 0, 50000L);
        assertThat(complete.missingFields()).isEmpty();
        // Completeness does not decide balance/limits; the processor still checks those.
        assertThat(complete.totalAmount()).isEqualTo(50000L);
    }
}
