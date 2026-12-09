package io.marketplace.services.chat.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.marketplace.services.chat.client.banking.response.BankInfo;
import io.marketplace.services.chat.client.banking.response.FundingAccount;
import io.marketplace.services.chat.feature.topup.TopupDraftState;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;

import org.junit.jupiter.api.Test;

class DraftCompletenessTest {
    private final FundingAccount source = new FundingAccount("source-demo", "Demo account");
    private final BankInfo bank = new BankInfo("970436", "Vietcombank");

    @Test
    void transferChecksTheMergedDraftAndRequiresLookupNameOnlyAfterBankAndAccount() {
        TransferDraftState empty = TransferDraftState.builder().build();
        assertThat(empty.missingFields())
                .containsExactly("bank", "account_no", "amount", "source_account");
        TransferDraftState draft =
                TransferDraftState.builder()
                        .bank(bank)
                        .account("0012345678")
                        .sourceAccount(source)
                        .amount(500000L)
                        .build();
        TransferDraftState unresolved = draft;
        assertThat(unresolved.lookupFailed()).isTrue();
        assertThat(unresolved.missingFields()).containsExactly("beneficiary_name");
        draft.amount(null);
        assertThat(draft.missingFields()).containsExactly("beneficiary_name", "amount");
        draft.amount(500000L);
        draft.beneficiaryName("OFFICIAL NAME").reference("tien cho");
        assertThat(draft.missingFields()).isEmpty();
        draft.reference(null);
        assertThat(draft.missingFields()).isEmpty();
    }

    @Test
    void topupSeparatesPhoneProviderAmountAndSourceFromComputedFeeAndTotal() {
        TopupDraftState empty = TopupDraftState.builder().build();
        assertThat(empty.missingFields())
                .containsExactly("phone_number", "amount", "source_account");
        TopupDraftState unknownProvider =
                TopupDraftState.builder()
                        .sourceAccount(source)
                        .phoneNumber("0951234567")
                        .amount(50000L)
                        .totalAmount(50000L)
                        .build();
        assertThat(unknownProvider.missingFields()).containsExactly("provider_code");
        TopupDraftState complete =
                TopupDraftState.builder()
                        .sourceAccount(source)
                        .phoneNumber("0981234567")
                        .providerCode("VIETTEL")
                        .providerName("Viettel")
                        .amount(50000L)
                        .totalAmount(50000L)
                        .build();
        assertThat(complete.missingFields()).isEmpty();
        // Completeness does not decide balance/limits; the processor still checks those.
        assertThat(complete.totalAmount()).isEqualTo(50000L);
    }
}
