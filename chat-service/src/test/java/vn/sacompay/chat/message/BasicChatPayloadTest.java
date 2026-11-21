package vn.sacompay.chat.message;

import static org.assertj.core.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class BasicChatPayloadTest {
    @Test
    void stripsAdvancedDraftDataInNestedHistoryAndReplayWithoutChangingInternalState() {
        var draft = new LinkedHashMap<String, Object>();
        draft.put("draft_id", "d1");
        draft.put("version", 2);
        draft.put("status", "PENDING_INPUT");
        draft.put("amount", null);
        draft.put("missing_fields", List.of("amount"));
        for (String field :
                List.of(
                        "sources",
                        "field_states",
                        "review_ready",
                        "is_new_recipient",
                        "source_options",
                        "action_button",
                        "_options")) draft.put(field, "internal");
        var message =
                Map.<String, Object>of(
                        "blocks", List.of(Map.of("type", "transfer_draft", "draft", draft)));
        var response =
                Map.<String, Object>of("assistant_message", message, "items", List.of(message));
        var basic = BasicChatPayload.project(response);
        assertThat(basic.toString()).doesNotContain("internal", "source_options", "field_states");
        assertThat(basic.toString()).contains("d1", "version=2", "missing_fields=[amount]");
        assertThat(draft).containsEntry("source_options", "internal").containsEntry("amount", null);
    }
}
