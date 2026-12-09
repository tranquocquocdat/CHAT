package io.marketplace.services.chat.message;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.entity.ChatMessageEntity;
import io.marketplace.services.chat.entity.TaskDraftEntity;
import io.marketplace.services.chat.feature.topup.TopupDraftState;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.mapper.ChatMapper;
import io.marketplace.services.chat.model.api.*;
import io.marketplace.services.chat.model.api.Attachment;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.ChatMessage.RoleEnum;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.api.TopupDraft;
import io.marketplace.services.chat.model.api.TransactionReceipt;
import io.marketplace.services.chat.model.api.TransferDraft;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import java.util.List;

class ChatMapperTest {
    private final Json json = new Json(new ObjectMapper());
    private final ChatMapper mapper = new ChatMapper(json);

    @Test
    void mutableApiOptionsAreCopiedForDraftAndResponseSnapshots() {
        TransferDraftState draft =
                TransferDraftState.builder()
                        .draftId("transfer")
                        .beneficiaryOptions(
                                List.of(
                                        new BeneficiaryOption(
                                                "Original", "970415", "Bank", "001234")))
                        .build();
        TransferDraftState copy = draft.copy();
        copy.beneficiaryOptions().getFirst().setDisplayName("Changed copy");
        TransferDraft response = (TransferDraft) ChatMapper.draft(draft);
        response.getBeneficiaryOptions().getFirst().setAccountNo("999999");
        assertThat(draft.beneficiaryOptions().getFirst().getDisplayName()).isEqualTo("Original");
        assertThat(draft.beneficiaryOptions().getFirst().getAccountNo()).isEqualTo("001234");
        assertThat(copy.beneficiaryOptions().getFirst().getAccountNo()).isEqualTo("001234");
    }

    @Test
    void retiredReplayShapeIsRejectedInsteadOfBeingReinterpreted() {
        assertThatThrownBy(
                        () ->
                                mapper.replay(
                                        """
            {"chat_id":"chat","assistant_message":{"message_id":"message",
             "role":"SAMI","blocks":[{"type":"text","content":"old format"}]}}
            """))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void retiredBlocksAreNotSupported() {
        assertThatThrownBy(
                        () ->
                                mapper.message(
                                        """
            {"role":"SAMI","active_draft":null,"blocks":[{"type":"text","content":"old"}]}
            """))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void entityIdentityAndTimestampAreAuthoritative() {
        ChatMessage body =
                ChatMapper.message(
                        "json-id",
                        ChatMessage.RoleEnum.USER,
                        "2026-12-07T00:00:00Z",
                        "hello",
                        null,
                        null,
                        null);
        ChatMessage result =
                mapper.message(new ChatMessageEntity("row-id", "chat", 123, json.write(body)));
        assertThat(result.getMessageId()).isEqualTo("row-id");
        assertThat(result.getCreatedAt()).isEqualTo("1970-01-01T00:00:00.123Z");
        assertThat(result.getText()).isEqualTo("hello");
    }

    @Test
    void nullableTopupOptionsNormalizeUsingResponseAccessors() {
        ChatMessage message =
                mapper.message(
                        """
            {"messageId":"message","role":"SAMI","createdAt":"2026-12-07T00:00:00Z","draft":{
              "draftId":"topup","version":1,"taskType":"mobile.topup","status":"PENDING_INPUT",
              "fee":null,"missingFields":null,"amountOptions":null,"defaultAmount":777}}
            """);
        TopupDraft draft = (TopupDraft) message.getDraft();
        assertThat(draft.getAmountOptions()).isEmpty();
        assertThat(draft.getMissingFields()).isEmpty();
        assertThat(draft.getDefaultAmount()).isNull();
        assertThat(draft.getFee()).isZero();
    }

    @Test
    void transferAndTopupSnapshotsRoundTripWithoutLosingOptions() {
        TransferDraft transfer =
                new TransferDraft(
                                "transfer",
                                2,
                                "PENDING_INPUT",
                                "transfer.domestic",
                                List.of("amount"))
                        .targetAccount("0012345678")
                        .beneficiaryOptions(
                                List.of(
                                        new BeneficiaryOption(
                                                "Receiver", "970415", "Bank", "0012345678")));
        TopupDraft topup =
                new TopupDraft("topup", 3, "PENDING_INPUT", "mobile.topup", 0L, List.of("amount"))
                        .phoneNumber("0900000000")
                        .amountOptions(List.of(10000L, 20000L))
                        .defaultAmount(10000L);
        for (DraftView draft : List.of(transfer, topup)) {
            ChatMessage message =
                    ChatMapper.message(
                            "message",
                            ChatMessage.RoleEnum.SAMI,
                            "2026-12-07T00:00:00Z",
                            "Choose",
                            null,
                            draft,
                            null);
            assertThat(mapper.message(json.write(message))).isEqualTo(message);
        }
    }

    @Test
    void explicitNullSnapshotRemainsNullInMessageAndReplay() {
        ChatMessage message =
                ChatMapper.message(
                        "closed",
                        ChatMessage.RoleEnum.SAMI,
                        "2026-12-07T00:00:00Z",
                        "Cancelled",
                        null,
                        null,
                        null);
        SendResponse replay = new SendResponse("chat", List.of(message));
        assertThat(mapper.message(json.write(message)).getDraft()).isNull();
        assertThat(mapper.replay(json.write(replay))).isEqualTo(replay);
    }

    @Test
    void sourceDraftTypeComesFromEntityColumn() {
        TransferDraftState transfer =
                TransferDraftState.builder().draftId("transfer").amount(100000L).build();
        TopupDraftState topup =
                TopupDraftState.builder()
                        .draftId("topup")
                        .phoneNumber("0900000000")
                        .amount(20000L)
                        .build();
        assertThat(mapper.readDraft(mapper.draftEntity("chat", transfer))).isEqualTo(transfer);
        assertThat(mapper.readDraft(mapper.draftEntity("chat", topup))).isEqualTo(topup);
        assertThat(mapper.readDraft(null)).isNull();
        TaskDraftEntity unsupported = new TaskDraftEntity("id", "chat", 1, "{}", "unsupported");
        assertThatThrownBy(() -> mapper.readDraft(unsupported))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void imageUrlSurvivesStorageRoundTrip() {
        Attachment image =
                new Attachment("image/png").url("/sami/v1/chats/chat/messages/message/image");
        ChatMessage message =
                ChatMapper.message(
                        "message",
                        ChatMessage.RoleEnum.USER,
                        "2026-12-07T00:00:00Z",
                        "Read image",
                        image,
                        null,
                        null);
        assertThat(mapper.message(mapper.messageEntity("chat", message))).isEqualTo(message);
    }

    @Test
    void transactionResultSurvivesStorageAndReplay() {
        for (RoleEnum role :
                List.of(ChatMessage.RoleEnum.TRANSFER_SYSTEM, ChatMessage.RoleEnum.TOPUP_SYSTEM)) {
            TransactionReceipt receipt =
                    new TransactionReceipt(
                            "draft",
                            1,
                            role == ChatMessage.RoleEnum.TRANSFER_SYSTEM
                                    ? TransactionReceipt.TaskTypeEnum.TRANSFER_DOMESTIC
                                    : TransactionReceipt.TaskTypeEnum.MOBILE_TOPUP,
                            "transaction",
                            TransactionReceipt.StatusEnum.SUCCEEDED,
                            100000L,
                            null);
            ChatMessage message =
                    ChatMapper.message(
                            "message",
                            role,
                            "2026-12-07T00:00:00Z",
                            "Success",
                            null,
                            null,
                            receipt);
            assertThat(mapper.message(mapper.messageEntity("chat", message))).isEqualTo(message);
            SendResponse response = new SendResponse("chat", List.of(message));
            assertThat(mapper.replay(json.write(response))).isEqualTo(response);
        }
    }

    @Test
    void invalidStoredJsonDoesNotFallbackToAnotherSchema() {
        assertThatThrownBy(() -> mapper.message("not-json"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(
                        () ->
                                mapper.message(
                                        """
            {"messageId":"message","role":"SAMI","draft":{"taskType":"unsupported"}}
            """))
                .isInstanceOf(IllegalStateException.class);
    }
}
