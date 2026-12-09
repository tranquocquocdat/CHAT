package io.marketplace.services.chat.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.marketplace.services.chat.client.banking.response.FundingAccount;
import io.marketplace.services.chat.entity.ChatMessageEntity;
import io.marketplace.services.chat.entity.TaskDraftEntity;
import io.marketplace.services.chat.feature.shared.DraftProgress;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.feature.topup.TopupDraftState;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.mapper.ChatMapper;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Objects;

class TypedDraftEqualityTest {
    private final Json json = new Json(JsonMapper.builder().build());

    @Test
    void typedEqualityPreservesSerializedDraftComparison() {
        TransferDraftState transfer =
                TransferDraftState.builder().draftId("transfer").amount(100000L).build();
        TopupDraftState topup =
                TopupDraftState.builder().draftId("topup").phoneNumber("0978654321").build();
        List<TaskDraft> drafts =
                List.of(
                        transfer,
                        transfer.copy(),
                        transfer.withVersion(2),
                        transfer.withStatus("CLOSED"),
                        transfer.copy().reference("new reference"),
                        transfer.copy().progress(null),
                        transfer.copy()
                                .progress(DraftProgress.builder().lastQuestion("Amount?").build()),
                        transfer.copy().sourceAccount(new FundingAccount("source", "Account")),
                        topup,
                        topup.copy(),
                        topup.copy().fee(1000),
                        topup.copy().totalAmount(101000L),
                        topup.copy().amountOptions(List.of(10000L, 20000L)),
                        topup.withVersion(2));
        for (TaskDraft left : drafts) {
            for (TaskDraft right : drafts) {
                assertThat(Objects.equals(left, right))
                        .isEqualTo(
                                json.mapper
                                        .valueToTree(left)
                                        .equals(json.mapper.valueToTree(right)));
            }
        }
    }

    @Test
    void canonicalMessagesAndReplayUseTheSamePublicModel() {
        ChatMapper stored = new ChatMapper(json);
        String body =
                """
            {"messageId":"message","role":"USER","createdAt":"2026-12-07T00:00:00Z",
             "text":"hello","draft":null,"attachment":null,"transaction":null}
            """;
        ChatMessage message = stored.message(body);
        ChatMessageEntity row = new ChatMessageEntity("message", "chat", 123, body);
        assertThat(stored.message(row).getCreatedAt()).isEqualTo("1970-01-01T00:00:00.123Z");
        assertThat(stored.replay("{\"chatId\":\"chat\",\"messages\":[" + body + "]}").getMessages())
                .containsExactly(message);
    }

    @Test
    void camelCaseSnapshotsStillNormalizeTopupSuggestions() {
        ChatMapper stored = new ChatMapper(json);
        ChatMessage message =
                stored.message(
                        """
            {"messageId":"message","role":"SAMI","createdAt":"2026-12-07T00:00:00Z",
             "text":"Amount?","draft":{"draftId":"draft","version":1,
             "taskType":"mobile.topup","status":"PENDING_INPUT",
             "amountOptions":[10000],"defaultAmount":20000}}
            """);
        JsonNode draft = json.mapper.valueToTree(message.getDraft());
        assertThat(draft.path("defaultAmount").isNull()).isTrue();
        assertThat(draft.path("fee").asLong()).isZero();
        assertThat(draft.path("missingFields").isArray()).isTrue();
    }

    @Test
    void entityMappingsRoundTripTypedValues() {
        ChatMapper mapper = new ChatMapper(json);
        for (TaskDraft draft :
                List.of(
                        TransferDraftState.builder().draftId("transfer").amount(100000L).build(),
                        TopupDraftState.builder()
                                .draftId("topup")
                                .phoneNumber("0978654321")
                                .amount(20000L)
                                .build())) {
            TaskDraftEntity entity = mapper.draftEntity("chat", draft);
            assertThat(entity.getChatId()).isEqualTo("chat");
            assertThat(entity.getTaskType()).isEqualTo(draft.taskType().code());
            assertThat(mapper.readDraft(entity)).isEqualTo(draft);
        }
        ChatMessage message =
                ChatMapper.message(
                        "message",
                        io.marketplace.services.chat.model.api.ChatMessage.RoleEnum.SAMI,
                        "2026-12-07T00:00:00Z",
                        "Ready",
                        null,
                        null,
                        null);
        assertThat(mapper.message(mapper.messageEntity("chat", message))).isEqualTo(message);
    }

    @Test
    void completeCurrentTopupStillRemovesUnavailableDefault() {
        ChatMapper mapper = new ChatMapper(json);
        TopupDraftState state =
                TopupDraftState.builder()
                        .draftId("topup")
                        .amountOptions(List.of(10000L))
                        .defaultAmount(10000L)
                        .build();
        DraftView snapshot = ChatMapper.draft(state);
        ((io.marketplace.services.chat.model.api.TopupDraft) snapshot).setDefaultAmount(20000L);
        ChatMessage message =
                ChatMapper.message(
                        "message",
                        io.marketplace.services.chat.model.api.ChatMessage.RoleEnum.SAMI,
                        "2026-12-07T00:00:00Z",
                        "Choose amount",
                        null,
                        snapshot,
                        null);
        ChatMessage result = mapper.message(mapper.messageEntity("chat", message));
        assertThat(
                        ((io.marketplace.services.chat.model.api.TopupDraft) result.getDraft())
                                .getDefaultAmount())
                .isNull();
    }
}
