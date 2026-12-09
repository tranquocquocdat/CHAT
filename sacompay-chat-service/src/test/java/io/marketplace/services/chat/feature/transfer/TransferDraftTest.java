package io.marketplace.services.chat.feature.transfer;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.client.banking.response.BankInfo;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import java.util.List;

class TransferDraftTest {
    @Test
    void legacyWorkflowIsIgnoredAndCopiesKeepOnlyBusinessDataAndIndependentProgress()
            throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        TransferDraftState draft =
                mapper.readValue(
                        """
                {"draft_id":"d1","version":3,"target_account":"001234","amount":500000,
                 "_origin":"qr","_recipient_in_contacts":false,"_amount_conflict":true,
                 "_ask_reference":true,"_clarify_correction":true,
                 "_candidate_choices":{"amount":["500000","600000"]},
                 "_options":[{"ref":"opt","label":"500k","detail":"verified","value":"500000"}],
                 "_option_field":"amount","missing_fields":["amount"],
                 "field_states":{"amount":"error"},"_last_question":"Amount?",
                 "bank_options":[],"future_metadata":["ignored"]}
                """,
                        TransferDraftState.class);
        TransferDraftState copy = draft.copy();
        assertThat(copy).isEqualTo(draft).isNotSameAs(draft);
        assertThat(copy.account()).isEqualTo("001234");
        copy.amount(600000L).bank(new BankInfo("970436", "VCB"));
        copy.progress().missingFields(List.of()).lastQuestion("Updated");
        assertThat(draft.amount()).isEqualTo(500000L);
        assertThat(draft.progress().missingFields()).containsExactly("amount");
        assertThat(draft.progress().lastQuestion()).isEqualTo("Amount?");
        assertThat(mapper.writeValueAsString(copy))
                .doesNotContain(
                        "future_metadata",
                        "bank_options",
                        "_candidate_choices",
                        "_options",
                        "_origin",
                        "_amount_conflict",
                        "_clarify_correction",
                        "field_states");
    }

    @Test
    void versionAndStatusUpdatesDoNotMutateTheOriginal() {
        TransferDraftState draft = TransferDraftState.builder().draftId("draft").build();
        TransferDraftState changed = draft.withVersion(2).withStatus("CLOSED");
        assertThat(draft.version()).isEqualTo(1);
        assertThat(draft.status()).isEqualTo("PENDING_INPUT");
        assertThat(changed.version()).isEqualTo(2);
        assertThat(changed.status()).isEqualTo("CLOSED");
        assertThat(draft.copy()).isEqualTo(draft);
    }
}
