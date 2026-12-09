package io.marketplace.services.chat.orchestrator;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.TestServices;
import io.marketplace.services.chat.client.ai.AiClient;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.banking.mock.Fixtures;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.feature.topup.TopupDraftState;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.ImageInput;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.orchestrator.handler.ConversationHandler;
import io.marketplace.services.chat.orchestrator.handler.DomesticTransferHandler;
import io.marketplace.services.chat.orchestrator.handler.MobileTopupHandler;
import io.marketplace.services.chat.orchestrator.intent.IntentContext;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

class ConversationOrchestratorTest {
    @Test
    void nonDraftIntentCanAnswerWithoutBeingBlockedByOtherRelationAndPreservesDraft() {
        TransferDraftState previous = TransferDraftState.builder().draftId("existing").build();
        ConversationHandler qa =
                new ConversationHandler() {
                    public String intent() {
                        return "faq.answer";
                    }

                    public ProcessedTurn handle(IntentContext context) {
                        return io.marketplace.services.chat.feature.shared.ProcessedTurn.builder()
                                .draft(context.previousDraft())
                                .text("grounded answer")
                                .build();
                    }
                };
        response.set(
                new AiClient.Answer(
                        UnderstandResponse.builder()
                                .schema_version(1)
                                .request_id("r")
                                .intent("faq.answer")
                                .relation("other")
                                .change_type("none")
                                .language("vi")
                                .fields(null)
                                .safety(null)
                                .image(null)
                                .meta(null)
                                .build(),
                        null));
        ConversationOrchestrator orchestrator =
                new ConversationOrchestrator(
                        ai,
                        new ConversationHandlerRegistry(List.of(qa)),
                        TestServices.messages(),
                        new ConversationDecisionResolver(),
                        new io.marketplace.services.chat.orchestrator.handler.DraftLifecycleHandler(
                                TestServices.messages()));
        ProcessedTurn result = orchestrator.process("demo-alice", "qa", text("question"), previous);
        assertThat(result.text()).isEqualTo("grounded answer");
        assertThat(result.draft()).isSameAs(previous);
        assertThat(result.closeDraft()).isFalse();
        assertThat(calls).hasValue(1);
    }

    final Json json = new Json(new ObjectMapper());
    final Fixtures fixtures = new Fixtures("sacompay");
    final AtomicReference<AiClient.Answer> response = new AtomicReference<>();
    final AtomicReference<MessageRequest> received = new AtomicReference<>();
    final AtomicReference<TaskDraft> receivedDraft = new AtomicReference<>();
    final AtomicInteger calls = new AtomicInteger();
    final AiClient ai =
            new AiClient(json, "http://127.0.0.1:1", "demo", 50) {
                @Override
                public Answer understand(
                        String turn,
                        MessageRequest input,
                        TaskDraft draft,
                        List<ChatMessage> history) {
                    calls.incrementAndGet();
                    received.set(input);
                    receivedDraft.set(draft);
                    return response.get();
                }
            };
    final ConversationOrchestrator router =
            new ConversationOrchestrator(
                    ai,
                    new ConversationHandlerRegistry(
                            List.of(
                                    new DomesticTransferHandler(
                                            TestServices.transferProcessor(fixtures)),
                                    new MobileTopupHandler(TestServices.topupProcessor(fixtures)))),
                    TestServices.messages(),
                    new ConversationDecisionResolver(),
                    new io.marketplace.services.chat.orchestrator.handler.DraftLifecycleHandler(
                            TestServices.messages()));

    MessageRequest text(String value) {
        return new MessageRequest("test", MessageRequest.TypeEnum.TEXT)
                .text(value)
                .language("vi")
                .image(null);
    }

    Map<String, Object> candidate(Object value, String evidence) {
        return Map.of("value", value, "evidence", evidence, "from", "text");
    }

    void reply(String intent, String relation, Map<String, Object> fields) {
        reply(intent, relation, "fill", fields);
    }

    void reply(String intent, String relation, String change, Map<String, Object> fields) {
        UnderstandResponse body =
                json.mapper.convertValue(
                        Map.of(
                                "schema_version",
                                1,
                                "intent",
                                intent,
                                "relation",
                                relation,
                                "change_type",
                                change,
                                "fields",
                                fields),
                        UnderstandResponse.class);
        response.set(new AiClient.Answer(body, null));
    }

    @Test
    void changingRecipientDuringContinuationStartsCleanWithoutCarryingOldMoneyOrContent() {
        TransferDraftState previous =
                TransferDraftState.builder()
                        .draftId("previous")
                        .amount(500000L)
                        .reference("old content")
                        .build();
        reply("transfer.domestic", "continue", "new_recipient", Map.of());
        ProcessedTurn result =
                router.process(
                        "demo-alice", "new-recipient", text("Chuyển cho người khác"), previous);
        assertThat(result.draft().draftId()).isNotEqualTo(previous.draftId());
        assertThat(result.draft().amount()).isNull();
        assertThat(((TransferDraftState) result.draft()).reference()).isNotEqualTo("old content");
        assertThat(result.closeDraft()).isTrue();
        assertThat(previous.amount()).isEqualTo(500000L);
        assertThat(calls).hasValue(1);
    }

    @Test
    void terminalDraftIsNotSentAsAiTaskStateOrUpdatedByCorrection() {
        TransferDraftState previous =
                TransferDraftState.builder()
                        .draftId("finished")
                        .status("SUCCEEDED")
                        .amount(500000L)
                        .build();
        reply(
                "transfer.domestic",
                "continue",
                "correction",
                Map.of("amount", List.of(candidate(600000, "600k"))));
        ProcessedTurn result = router.process("demo-alice", "fresh", text("Sửa 600k"), previous);
        assertThat(receivedDraft.get()).isNull();
        assertThat(result.draft().draftId()).isNotEqualTo(previous.draftId());
        assertThat(result.draft().amount()).isEqualTo(600000L);
        assertThat(result.closeDraft()).isFalse();
        assertThat(previous.status()).isEqualTo("SUCCEEDED");
    }

    @Test
    void cancelDoesNotCloseAnotherTaskOrClaimSuccessWithoutAnOpenDraft() {
        reply("transfer.domestic", "continue", "cancel", Map.of());
        ProcessedTurn missing =
                router.process("demo-alice", "cancel-empty", text("Hủy chuyển tiền"), null);
        assertThat(missing.draft()).isNull();
        assertThat(missing.closeDraft()).isFalse();
        assertThat(missing.text()).contains("chưa có phiếu");
        TopupDraftState topup = TopupDraftState.builder().draftId("topup").amount(100000L).build();
        ProcessedTurn mismatch =
                router.process("demo-alice", "cancel-other", text("Hủy chuyển tiền"), topup);
        assertThat(mismatch.draft()).isSameAs(topup);
        assertThat(mismatch.closeDraft()).isFalse();
        reply("mobile.topup", "continue", "cancel", Map.of());
        ProcessedTurn cancelled =
                router.process("demo-alice", "cancel-topup", text("Hủy nạp"), topup);
        assertThat(cancelled.draft()).isNull();
        assertThat(cancelled.closeDraft()).isTrue();
    }

    @Test
    void routesOneAiCallAndKeepsFormEditsLocal() {
        reply(
                "mobile.topup",
                "new",
                Map.of(
                        "phone_number", List.of(candidate("0981234567", "0981234567")),
                        "amount", List.of(candidate(50000, "50k"))));
        ProcessedTurn result =
                router.process("demo-alice", "t", text("Nạp 50k cho 0981234567"), null);
        assertThat(result.draft()).isInstanceOf(TopupDraftState.class);
        assertThat(result.draft().status()).isEqualTo(DraftStatus.PENDING_CONFIRM.name());
        assertThat(calls).hasValue(1);
        ProcessedTurn edited =
                TestServices.topupProcessor(new Fixtures("sacompay"))
                        .edit(
                                "demo-alice",
                                (TopupDraftState) result.draft(),
                                new DraftChanges()
                                        .bankCode(null)
                                        .accountNo(null)
                                        .amount(100000L)
                                        .reference(null)
                                        .sourceAccountRef(null)
                                        .phoneNumber(null));
        assertThat(edited.draft().amount()).isEqualTo(100000L);
        assertThat(calls).hasValue(1);
    }

    @Test
    void aiIntentControlsRoutingWithoutTextHeuristics() {
        reply("transfer.domestic", "new", Map.of());
        ProcessedTurn result = router.process("demo-alice", "t", text("Nạp điện thoại"), null);
        assertThat(result.draft()).isInstanceOf(TransferDraftState.class);
    }

    @Test
    void switchingTasksCreatesNewDraftAndClosesPrevious() {
        reply("transfer.domestic", "new", Map.of());
        TaskDraft previous = router.process("demo-alice", "t", text("Chuyển tiền"), null).draft();
        reply("mobile.topup", "new", Map.of());
        ProcessedTurn next = router.process("demo-alice", "t2", text("Nạp điện thoại"), previous);
        assertThat(next.draft()).isInstanceOf(TopupDraftState.class);
        assertThat(next.draft().draftId()).isNotEqualTo(previous.draftId());
        assertThat(next.closeDraft()).isTrue();
    }

    @Test
    void unknownOrUnrelatedResponseKeepsCurrentDraft() {
        reply("mobile.topup", "new", Map.of());
        TaskDraft previous =
                router.process("demo-alice", "t", text("Nạp điện thoại"), null).draft();
        reply("unknown", "other", Map.of());
        assertThat(router.process("demo-alice", "t2", text("Xin chào"), previous).draft())
                .isSameAs(previous);
        reply("mobile.topup", "other", Map.of());
        assertThat(router.process("demo-alice", "t3", text("Tin khác"), previous).draft())
                .isSameAs(previous);
    }

    @Test
    void otherRelationForDifferentSupportedTaskStartsTransferInsteadOfRepeatingPhoneQuestion() {
        reply("mobile.topup", "new", Map.of("amount", List.of(candidate(100000, "100k"))));
        TaskDraft previous = router.process("demo-alice", "topup", text("Nạp 100k"), null).draft();
        reply("transfer.domestic", "other", Map.of());
        calls.set(0);
        ProcessedTurn result =
                router.process("demo-alice", "transfer", text("chuyển tiền cho anh NAM"), previous);
        assertThat(result.draft()).isInstanceOf(TransferDraftState.class);
        assertThat(result.draft().draftId()).isNotEqualTo(previous.draftId());
        assertThat(result.draft().amount()).isNull();
        assertThat(result.draft().progress().missingFields()).doesNotContain("phone_number");
        assertThat(result.closeDraft()).isTrue();
        assertThat(calls).hasValue(1);
    }

    @Test
    void otherRelationAlsoAllowsSwitchFromTransferToTopup() {
        reply("transfer.domestic", "new", Map.of("amount", List.of(candidate(500000, "500k"))));
        TaskDraft previous =
                router.process("demo-alice", "transfer", text("Chuyển mẹ 500k"), null).draft();
        reply("mobile.topup", "other", Map.of());
        ProcessedTurn result =
                router.process("demo-alice", "topup", text("Nạp điện thoại"), previous);
        assertThat(result.draft()).isInstanceOf(TopupDraftState.class);
        assertThat(result.draft().draftId()).isNotEqualTo(previous.draftId());
        assertThat(result.draft().amount()).isNull();
        assertThat(result.closeDraft()).isTrue();
    }

    @Test
    void differentIntentWithoutBusinessChangeDoesNotCloseCurrentTask() {
        reply("mobile.topup", "new", Map.of());
        TaskDraft previous =
                router.process("demo-alice", "topup", text("Nạp điện thoại"), null).draft();
        reply("transfer.domestic", "other", "none", Map.of());
        ProcessedTurn result =
                router.process(
                        "demo-alice", "question", text("Chuyển tiền có mất phí không?"), previous);
        assertThat(result.draft()).isSameAs(previous);
        assertThat(result.closeDraft()).isFalse();
    }

    @Test
    void sendsOriginalImageOnceAndPreservesDraftOnAiFailureWithoutFallback() {
        reply("mobile.topup", "new", Map.of());
        TaskDraft previous =
                router.process("demo-alice", "t", text("Nạp điện thoại"), null).draft();
        MessageRequest image =
                new MessageRequest("image", MessageRequest.TypeEnum.IMAGE)
                        .text(null)
                        .language("vi")
                        .image(
                                new ImageInput(
                                        ImageInput.MediaTypeEnum.fromValue("image/png"),
                                        "original-image"));
        calls.set(0);
        response.set(new AiClient.Answer(null, ErrorCode.AI_TIMEOUT));
        ProcessedTurn result = router.process("demo-alice", "image", image, previous);
        assertThat(calls).hasValue(1);
        assertThat(received).hasValue(image);
        assertThat(result.draft()).isSameAs(previous);
        assertThat(result.closeDraft()).isFalse();
        assertThat(result.text()).contains("Chưa phân tích");
    }

    @Test
    void unsuccessfulImageAnalysisDoesNotUseExtractedFields() {
        UnderstandResponse body =
                json.mapper.convertValue(
                        Map.of(
                                "schema_version",
                                1,
                                "intent",
                                "transfer.domestic",
                                "relation",
                                "new",
                                "change_type",
                                "fill",
                                "fields",
                                Map.of("amount", List.of(candidate(50000, "50k"))),
                                "image",
                                Map.of("status", "UNREADABLE")),
                        UnderstandResponse.class);
        response.set(new AiClient.Answer(body, null));
        MessageRequest input =
                new MessageRequest("image", MessageRequest.TypeEnum.IMAGE)
                        .text("50k")
                        .language("vi")
                        .image(
                                new ImageInput(
                                        ImageInput.MediaTypeEnum.fromValue("image/png"), "image"));
        ProcessedTurn result = router.process("demo-alice", "image", input, null);
        assertThat(result.draft()).isNull();
        assertThat(result.text()).contains("chưa đọc được ảnh");
        assertThat(calls).hasValue(1);
    }
}
