package vn.sacompay.chat.transfer;

import static org.assertj.core.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class TransferDraftTest {
    @Test
    void typedAccessKeepsThePersistedShapeAndDoesNotMutateOriginal() {
        var stored = new LinkedHashMap<String, Object>();
        stored.put("draft_id", "d1");
        stored.put("version", 3);
        stored.put("target_account", "001234");
        stored.put("amount", 500000);
        stored.put(
                "_candidate_choices",
                new LinkedHashMap<>(Map.of("amount", List.of("500000", "600000"))));
        stored.put("future_metadata", List.of("keep"));
        var draft = TransferDraft.copyOf(stored);
        assertThat(draft.account()).isEqualTo("001234");
        assertThat(draft.amount()).isEqualTo(500000L);
        draft.amount(600000L);
        draft.bank(Map.of("code", "970436", "name", "VCB"));
        assertThat(draft.bankCode()).isEqualTo("970436");
        assertThat(stored.get("amount")).isEqualTo(500000);
        draft.metadata().remove("_candidate_choices");
        assertThat(stored).containsKey("_candidate_choices");
        var snapshot = draft.snapshot();
        assertThat(snapshot).containsEntry("future_metadata", List.of("keep"));
        assertThat(snapshot).containsEntry("version", 3);
        draft.account("009999");
        assertThat(snapshot.get("target_account")).isEqualTo("001234");
    }
}
