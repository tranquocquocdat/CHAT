package vn.sacompay.chat.api;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.support.MessageRole;

import java.util.List;

class ChatMessageTest {
    private final ObjectMapper json =
            tools.jackson.databind.json.JsonMapper.builder()
                    .changeDefaultPropertyInclusion(
                            v -> v.withValueInclusion(JsonInclude.Include.NON_NULL))
                    .build();

    @Test
    void sendContainsOnlyChatIdAndOrderedMessagesAndAnExplicitEmptyDraft() throws Exception {
        var user =
                new ChatMessage("user", 2, MessageRole.USER, "now", "client", "hello", null, null);
        var sami = new ChatMessage("sami", 3, MessageRole.SAMI, "now", null, "Hello", null, null);
        var output =
                json.readTree(
                        json.writeValueAsString(new SendResponse("chat", List.of(user, sami))));
        assertThat(output.properties())
                .extracting(java.util.Map.Entry::getKey)
                .containsExactlyInAnyOrder("chat_id", "messages");
        assertThat(output.path("messages").get(1).has("draft")).isTrue();
        assertThat(output.path("messages").get(1).path("draft").isNull()).isTrue();
        assertThat(output.toString()).doesNotContain("blocks", "active_draft", "turn_id", "phase");
        assertThat(output.path("messages").get(0).path("client_msg_id").asText())
                .isEqualTo("client");
    }

    @Test
    void taskTypeDistinguishesTransferAndTopupSnapshotsWithoutCustomSerialization()
            throws Exception {
        DraftView transfer =
                new TransferDraftView(
                        "d1",
                        2,
                        "PENDING_INPUT",
                        "transfer.domestic",
                        null,
                        null,
                        "0012345",
                        null,
                        null,
                        null,
                        List.of("amount"));
        DraftView topup =
                new TopupDraftView(
                        "d2",
                        3,
                        "PENDING_CONFIRM",
                        "mobile.topup",
                        "0981234567",
                        "VIETTEL",
                        "Viettel",
                        50000L,
                        null,
                        0,
                        50000L,
                        List.of());
        for (DraftView draft : List.of(transfer, topup)) {
            var original =
                    new ChatMessage(
                            "sami", 3, MessageRole.SAMI, "now", null, "Review", null, draft);
            String encoded = json.writeValueAsString(original);
            var decoded = json.readValue(encoded, ChatMessage.class);
            assertThat(decoded).isEqualTo(original);
            assertThat(json.readTree(encoded).path("draft").path("task_type").asText())
                    .isEqualTo(draft.taskType());
        }
    }
}
