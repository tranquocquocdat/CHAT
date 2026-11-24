package vn.sacompay.chat.message;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.util.*;

class BasicChatPayloadTest {
    @Test
    void topupFieldsSurviveProjectionWhileInternalAndTransferFieldsDoNot() {
        var draft = new LinkedHashMap<String, Object>();
        draft.put("draft_id", "topup");
        draft.put("version", 2);
        draft.put("status", "PENDING_CONFIRM");
        draft.put("task_type", "mobile.topup");
        draft.put("_task_type", "mobile.topup");
        draft.put("phone_number", "0981234567");
        draft.put("provider_name", "Viettel");
        draft.put("amount", 50000L);
        draft.put("fee", 0L);
        draft.put("total_amount", 50000L);
        draft.put("missing_fields", List.of());
        draft.put("target_account", "not-a-topup-field");
        draft.put("_last_question", "internal");
        var result = BasicChatPayload.project(Map.of("draft", draft));
        var projected = vn.sacompay.chat.support.Json.map(result.get("draft"));
        assertThat(projected)
                .containsEntry("phone_number", "0981234567")
                .containsEntry("total_amount", 50000L)
                .doesNotContainKeys("_task_type", "_last_question", "target_account");
    }

    @Test
    void removesRetiredNoticeFromLegacyReplayAndHistoryButKeepsOtherMessages() {
        var retired =
                Map.of("type", "notice", "tb_code", "TB-30", "code", "TB-30", "content", "old");
        var codeOnly = Map.of("type", "notice", "code", "TB-30", "content", "old");
        var other = Map.of("type", "notice", "code", "TB-26", "content", "updated");
        var text = Map.of("type", "text", "content", "TB-30");
        var message = Map.<String, Object>of("blocks", List.of(retired, codeOnly, other, text));
        var response =
                BasicChatPayload.project(
                        Map.of("assistant_message", message, "items", List.of(message)));
        assertThat(response.toString())
                .doesNotContain("content=old")
                .contains("content=updated", "content=TB-30");
        assertThat((List<?>) message.get("blocks")).hasSize(4);
    }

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
