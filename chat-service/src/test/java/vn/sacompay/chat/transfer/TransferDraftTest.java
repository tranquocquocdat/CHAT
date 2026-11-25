package vn.sacompay.chat.transfer;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.model.Bank;

import java.util.List;

class TransferDraftTest {
    @Test
    void copyPreservesKnownLegacyWorkflowWithoutSharingMutableProgress() throws Exception {
        var mapper = new ObjectMapper();
        var draft =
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
                        TransferDraft.class);
        var copy = draft.copy();
        assertThat(copy).isEqualTo(draft).isNotSameAs(draft);
        assertThat(copy.account()).isEqualTo("001234");
        assertThat(copy.candidateChoices().amount()).containsExactly("500000", "600000");
        assertThat(copy.options().getFirst().ref()).isEqualTo("opt");
        assertThat(copy.amountConflict()).isTrue();
        assertThat(copy.askReference()).isTrue();
        assertThat(copy.clarifyCorrection()).isTrue();
        assertThat(copy.origin()).isEqualTo("qr");
        assertThat(copy.recipientInContacts()).isFalse();
        copy.amount(600000L).bank(new Bank("970436", "VCB"));
        copy.progress().missingFields(List.of()).lastQuestion("Updated");
        assertThat(draft.amount()).isEqualTo(500000L);
        assertThat(draft.progress().missingFields()).containsExactly("amount");
        assertThat(draft.progress().lastQuestion()).isEqualTo("Amount?");
        assertThat(mapper.writeValueAsString(copy))
                .doesNotContain("future_metadata", "bank_options");
    }

    @Test
    void versionAndStatusUpdatesDoNotMutateTheOriginal() {
        var draft = TransferDraft.create();
        var changed = draft.withVersion(2).withStatus("CLOSED");
        assertThat(draft.version()).isEqualTo(1);
        assertThat(draft.status()).isEqualTo("PENDING_INPUT");
        assertThat(changed.version()).isEqualTo(2);
        assertThat(changed.status()).isEqualTo("CLOSED");
        assertThat(draft.copy()).isEqualTo(draft);
    }
}
