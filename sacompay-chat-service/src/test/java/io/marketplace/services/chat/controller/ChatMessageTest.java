package io.marketplace.services.chat.controller;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.marketplace.services.chat.mapper.ChatMapper;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.ChatMessage.RoleEnum;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.api.TopupDraft;
import io.marketplace.services.chat.model.api.TransferDraft;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

class ChatMessageTest {
    private final ObjectMapper json =
            JsonMapper.builder()
                    .changeDefaultPropertyInclusion(
                            v -> v.withValueInclusion(JsonInclude.Include.NON_NULL))
                    .build();

    @Test
    void sendContainsOnlyChatIdAndOrderedMessagesAndAnExplicitEmptyDraft() throws Exception {
        ChatMessage user =
                ChatMapper.message("client", RoleEnum.USER, "now", "hello", null, null, null);
        ChatMessage sami =
                ChatMapper.message("sami", RoleEnum.SAMI, "now", "Hello", null, null, null);
        JsonNode output =
                json.readTree(
                        json.writeValueAsString(new SendResponse("chat", List.of(user, sami))));
        assertThat(output.properties())
                .extracting(Map.Entry::getKey)
                .containsExactlyInAnyOrder("chatId", "messages");
        assertThat(output.path("messages").get(1).has("draft")).isTrue();
        assertThat(output.path("messages").get(1).path("draft").isNull()).isTrue();
        assertThat(output.toString()).doesNotContain("blocks", "active_draft", "turn_id", "phase");
        assertThat(output.path("messages").get(0).has("clientMessageId")).isFalse();
    }

    @Test
    void taskTypeDistinguishesTransferAndTopupSnapshotsWithoutCustomSerialization()
            throws Exception {
        DraftView transfer =
                new TransferDraft("d1", 2, "PENDING_INPUT", "transfer.domestic", List.of("amount"))
                        .sourceAccount(ChatMapper.source(null))
                        .targetBank(ChatMapper.bank(null))
                        .targetAccount("0012345")
                        .beneficiaryName(null)
                        .amount(null)
                        .transferContent(null)
                        .beneficiaryOptions(List.of());
        DraftView topup =
                new TopupDraft("d2", 3, "PENDING_CONFIRM", "mobile.topup", (long) (0), List.of())
                        .phoneNumber("0981234567")
                        .providerCode("VIETTEL")
                        .providerName("Viettel")
                        .amount(50000L)
                        .sourceAccount(ChatMapper.source(null))
                        .totalAmount(50000L)
                        .amountOptions(List.of())
                        .defaultAmount(null);
        for (DraftView draft : List.of(transfer, topup)) {
            ChatMessage original =
                    ChatMapper.message("sami", RoleEnum.SAMI, "now", "Review", null, draft, null);
            String encoded = json.writeValueAsString(original);
            ChatMessage decoded = json.readValue(encoded, ChatMessage.class);
            assertThat(decoded).isEqualTo(original);
            assertThat(json.readTree(encoded).path("draft").path("taskType").asString())
                    .isEqualTo(draft.getTaskType());
        }
    }
}
