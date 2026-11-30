package vn.sacompay.chat.message;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import vn.sacompay.chat.api.dto.TopupDraftView;
import vn.sacompay.chat.persistence.ChatMessageEntity;
import vn.sacompay.chat.persistence.ChatMessageJpaRepository;
import vn.sacompay.chat.persistence.StoredChatJson;
import vn.sacompay.chat.persistence.TaskDraftEntity;
import vn.sacompay.chat.persistence.TaskDraftJpaRepository;
import vn.sacompay.chat.support.Json;

import java.util.List;
import java.util.Optional;

class StoredChatJsonTest {
    private final Json json = new Json(new ObjectMapper());
    private final StoredChatJson stored = new StoredChatJson(json);

    @Test
    void legacyTextOnlyMessageResolvesTheExactCurrentDraftInsteadOfClosingIt() {
        var messages = mock(ChatMessageJpaRepository.class);
        var drafts = mock(TaskDraftJpaRepository.class);
        var reader = new StoredChatJson(json, messages, drafts);
        String body =
                """
            {"draft_id":"d","version":3,"status":"PENDING_CONFIRM","amount":500000,
             "target_account":"0123456789","missing_fields":[]}
            """;
        when(drafts.findByDraftIdAndChatId("d", "c"))
                .thenReturn(
                        Optional.of(new TaskDraftEntity("d", "c", 3, body, "transfer.domestic")));
        String source =
                """
            {"role":"SAMI","active_draft":{"draft_id":"d","version":3},
             "blocks":[{"type":"text","content":"How can I help?"}]}
            """;
        var message = reader.message(new ChatMessageEntity("m", "c", 9, 123, source));
        assertThat(message.messageId()).isEqualTo("m");
        assertThat(message.text()).isEqualTo("How can I help?");
        assertThat(message.draft().draftId()).isEqualTo("d");
        assertThat(message.draft().version()).isEqualTo(3);
        assertThat(json.node(json.write(message)).path("draft").path("amount").asLong())
                .isEqualTo(500000);
        verifyNoInteractions(messages);
        assertThat(source).doesNotContain("amount");
    }

    @Test
    void legacyTextOnlyReplayRecoversItsHistoricalVersionAndNeverUsesANewerCurrentDraft() {
        var messages = mock(ChatMessageJpaRepository.class);
        var drafts = mock(TaskDraftJpaRepository.class);
        var reader = new StoredChatJson(json, messages, drafts);
        when(drafts.findByDraftIdAndChatId("d", "c"))
                .thenReturn(
                        Optional.of(
                                new TaskDraftEntity(
                                        "d",
                                        "c",
                                        4,
                                        "{\"draft_id\":\"d\",\"version\":4,\"amount\":600000}",
                                        "transfer.domestic")));
        String historical =
                """
            {"role":"SAMI","blocks":[{"type":"transfer_draft","draft":{
              "draft_id":"d","version":3,"amount":500000,"target_account":"0123456789"}}]}
            """;
        when(messages.findByChatIdAndSeqLessThanOrderBySeqDesc(eq("c"), eq(9L), any()))
                .thenReturn(List.of(new ChatMessageEntity("old", "c", 5, 100, historical)));
        String replay =
                """
            {"chat_id":"c","assistant_message":{"message_id":"m","sequence":9,"role":"SAMI",
             "blocks":[{"type":"text","content":"How can I help?"}]},
             "active_draft":{"draft_id":"d","version":3}}
            """;
        var result = reader.replay(replay);
        assertThat(result.messages().getLast().draft().draftId()).isEqualTo("d");
        assertThat(result.messages().getLast().draft().version()).isEqualTo(3);
        assertThat(json.write(result)).contains("500000").doesNotContain("600000");
        verify(messages).findByChatIdAndSeqLessThanOrderBySeqDesc(eq("c"), eq(9L), any());
        assertThat(historical).contains("transfer_draft");
        assertThat(replay).contains("active_draft");
    }

    @Test
    void unresolvedNonnullLegacyMarkerFailsInsteadOfInventingASnapshotOrReturningAClosure() {
        assertThatThrownBy(
                        () ->
                                stored.message(
                                        """
            {"role":"SAMI","active_draft":{"draft_id":"missing","version":3},
             "blocks":[{"type":"text","content":"Hello"}]}
            """))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Legacy active draft snapshot is unavailable");
        var messages = mock(ChatMessageJpaRepository.class);
        var drafts = mock(TaskDraftJpaRepository.class);
        var reader = new StoredChatJson(json, messages, drafts);
        assertThat(
                        reader.message(
                                        new ChatMessageEntity(
                                                "closed",
                                                "c",
                                                9,
                                                123,
                                                "{\"role\":\"SAMI\",\"active_draft\":null,\"blocks\":[]}"))
                                .draft())
                .isNull();
        verifyNoInteractions(messages, drafts);
    }

    @Test
    void legacyBlocksBecomeTextAndTypedDraftWithoutRetiredControlsOrPrivateFields() {
        String source =
                """
            {"role":"SAMI","active_draft":{"draft_id":"d1","version":2},"blocks":[
              {"type":"notice","tb_code":"TB-30","content":"retired"},
              {"type":"text","content":"Review your transfer"},
              {"type":"notice","content":"Check the recipient"},
              {"type":"transfer_draft","draft":{"draft_id":"d1","version":2,
                "target_account":"0012345","amount":null,"missing_fields":["amount"],
                "sources":{"amount":"internal"},"field_states":{},"_options":[],
                "bank_options":[],"_clarify_correction":true}},
              {"type":"option_list","options":[{"ref":"r","label":"retired option"}]},
              {"type":"amount_suggestions","values":[50000]}]}
            """;
        var message = stored.message(new ChatMessageEntity("m1", "chat", 5, 123, source));
        assertThat(message.messageId()).isEqualTo("m1");
        assertThat(message.sequence()).isEqualTo(5);
        assertThat(message.createdAt()).isEqualTo("1970-01-01T00:00:00.123Z");
        assertThat(message.text()).isEqualTo("Review your transfer\nCheck the recipient");
        assertThat(message.draft().draftId()).isEqualTo("d1");
        assertThat(message.draft().version()).isEqualTo(2);
        assertThat(message.draft().taskType()).isEqualTo("transfer.domestic");
        assertThat(json.write(message))
                .contains("0012345", "missingFields")
                .doesNotContain(
                        "blocks",
                        "active_draft",
                        "retired",
                        "sources",
                        "field_states",
                        "_options",
                        "bank_options",
                        "_clarify_correction",
                        "amount_suggestions");
        assertThat(source).contains("bank_options", "retired option");
    }

    @Test
    void legacyTopupBlockSuppliesTaskTypeAndStripsWrongTaskFields() {
        String source =
                """
            {"role":"SAMI","blocks":[{"type":"topup_draft","draft":{
              "draft_id":"topup","version":2,"status":"PENDING_CONFIRM",
              "phone_number":"0981234567","provider_name":"Viettel",
              "amount":50000,"fee":0,"total_amount":50000,"missing_fields":[],
              "target_account":"not-a-topup-field","_last_question":"internal"}}]}
            """;
        var message = stored.message(source);
        assertThat(message.draft()).isInstanceOf(TopupDraftView.class);
        assertThat(message.draft().taskType()).isEqualTo("mobile.topup");
        assertThat(json.write(message))
                .contains("0981234567", "totalAmount")
                .doesNotContain("_last_question", "target_account", "blocks");
    }

    @Test
    void explicitLegacyCloseMarkerOverridesTheOldSlip() {
        String source =
                """
            {"role":"SAMI","message_id":"closed","sequence":7,"active_draft":null,
             "blocks":[{"type":"text","content":"Cancelled"},
               {"type":"transfer_draft","draft":{"draft_id":"d1","version":2}}]}
            """;
        var message = stored.message(source);
        assertThat(message.messageId()).isEqualTo("closed");
        assertThat(message.sequence()).isEqualTo(7);
        assertThat(message.draft()).isNull();
        assertThat(json.node(json.write(message)).has("draft")).isTrue();
        assertThat(json.node(json.write(message)).path("draft").isNull()).isTrue();
    }

    @Test
    void legacyReplayUsesOuterCloseMarkerAndPreservesBothMessageIdentities() {
        String source =
                """
            {"chat_id":"c","turn_id":"t","phase":"CHAT","image_enabled":true,
             "user_message":{"message_id":"u","sequence":6,"role":"USER",
               "client_msg_id":"client","text":"cancel"},
             "assistant_message":{"message_id":"s","sequence":7,"role":"SAMI",
               "blocks":[{"type":"text","content":"Cancelled"},
                 {"type":"transfer_draft","draft":{"draft_id":"d1","version":2}}]},
             "active_draft":null,"blocks":[],"draft_status":"CLOSED"}
            """;
        var replay = stored.replay(source);
        assertThat(replay.chatId()).isEqualTo("c");
        assertThat(replay.messages())
                .extracting(message -> message.messageId())
                .containsExactly("u", "s");
        assertThat(replay.messages().getFirst().clientMessageId()).isEqualTo("client");
        assertThat(replay.messages().getLast().draft()).isNull();
        assertThat(replay.messages().getLast().text()).isEqualTo("Cancelled");
        assertThat(json.node(json.write(replay)).size()).isEqualTo(2);
        assertThat(json.write(replay)).doesNotContain("active_draft", "blocks", "turn_id", "phase");
    }

    @Test
    void oldActiveMarkerSelectsItsExactSnapshotFromMultipleSlips() {
        var message =
                stored.message(
                        """
            {"role":"SAMI","active_draft":{"draft_id":"current","version":3},"blocks":[
              {"type":"transfer_draft","draft":{"draft_id":"old","version":8}},
              {"type":"topup_draft","draft":{"draft_id":"current","version":3,
                "phone_number":"0981234567","amount":50000}}]}
            """);
        assertThat(message.draft().draftId()).isEqualTo("current");
        assertThat(message.draft().version()).isEqualTo(3);
        assertThat(message.draft()).isInstanceOf(TopupDraftView.class);
    }

    @Test
    void compactReplayRoundTripsWithoutAddingLegacyProperties() {
        String source =
                """
            {"chat_id":"c","messages":[
              {"message_id":"u","sequence":2,"role":"USER","client_msg_id":"client",
                "attachment":{"media_type":"image/png"},"draft":null},
              {"message_id":"s","sequence":3,"role":"SAMI","text":"Review","draft":{
                "draft_id":"d","version":1,"task_type":"transfer.domestic",
                "status":"PENDING_INPUT","target_account":"0012345","missing_fields":["amount"]}}]}
            """;
        var replay = stored.replay(source);
        assertThat(stored.replay(json.write(replay))).isEqualTo(replay);
        assertThat(replay.messages().getFirst().attachment().mediaType()).isEqualTo("image/png");
        assertThat(replay.messages().getLast().draft().version()).isEqualTo(1);
        assertThat(json.write(replay)).doesNotContain("blocks", "active_draft");
    }

    @Test
    void retiredDraftWorkflowFieldsRemainReadableWithoutRewritingTheDocument() {
        String source =
                """
            {"draft_id":"d","version":4,"status":"PENDING_INPUT","target_account":"0012345",
             "_candidate_choices":{"amount":[50000,100000]},"_options":[],"_origin":"qr",
             "_amount_conflict":true,"_clarify_correction":true,"_phase":"NEED_SELECTION",
             "missing_fields":["amount"],"_last_question":"How much?"}
            """;
        var draft = stored.draft(source);
        assertThat(draft.draftId()).isEqualTo("d");
        assertThat(draft.version()).isEqualTo(4);
        assertThat(draft.progress().lastQuestion()).isEqualTo("How much?");
        assertThat(source).contains("_candidate_choices", "_origin");
    }

    @Test
    void oldCompactReplayPreservesMessageIdentityAndBecomesCamelCaseWithoutWriting() {
        String legacy =
                """
            {"chat_id":"chat-1","messages":[
              {"message_id":"user-1","sequence":2,"role":"USER","created_at":"2026-11-30T00:00:00Z",
               "client_msg_id":"client-1","attachment":{"media_type":"image/png"},"draft":null},
              {"message_id":"sami-1","sequence":3,"role":"SAMI","created_at":"2026-11-30T00:00:01Z",
               "draft":{"draft_id":"draft-1","version":1,"task_type":"mobile.topup","status":"PENDING_INPUT",
                 "phone_number":"0981234567","fee":0,"missing_fields":["amount"]}}]}
            """;
        var replay = stored.replay(legacy);
        assertThat(replay.chatId()).isEqualTo("chat-1");
        assertThat(replay.messages().getFirst().messageId()).isEqualTo("user-1");
        assertThat(replay.messages().getFirst().clientMessageId()).isEqualTo("client-1");
        assertThat(replay.messages().getFirst().attachment().mediaType()).isEqualTo("image/png");
        assertThat(replay.messages().getLast().draft().draftId()).isEqualTo("draft-1");
        assertThat(json.write(replay))
                .contains("chatId", "messageId", "phoneNumber")
                .doesNotContain("chat_id", "message_id", "phone_number");
        assertThat(stored.replay(json.write(replay))).isEqualTo(replay);
    }
}
