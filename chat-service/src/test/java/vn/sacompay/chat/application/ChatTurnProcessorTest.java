package vn.sacompay.chat.application;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.topup.*;
import vn.sacompay.chat.transfer.*;

import java.util.*;
import java.util.concurrent.atomic.*;

class ChatTurnProcessorTest {
    final Json json = new Json(new ObjectMapper());
    final Fixtures fixtures = new Fixtures("sacompay");
    final AtomicReference<Map<String, Object>> response = new AtomicReference<>();
    final AtomicInteger calls = new AtomicInteger();
    final AiClient ai =
            new AiClient(json, fixtures, "http://localhost:1", "demo", 50) {
                @Override
                public Answer understand(
                        String turn,
                        MessageRequest input,
                        TaskDraft draft,
                        VietQrDecoder.Decoded qr) {
                    calls.incrementAndGet();
                    return new Answer(
                            json.mapper.convertValue(response.get(), UnderstandResponse.class),
                            null);
                }
            };
    final ChatTurnProcessor router =
            new ChatTurnProcessor(
                    fixtures,
                    ai,
                    new TransferProcessor(fixtures),
                    new MobileTopupProcessor(fixtures));

    MessageRequest text(String value) {
        return new MessageRequest("test", MessageType.TEXT, value, "vi", null, null);
    }

    Map<String, Object> candidate(Object value, String evidence) {
        return Map.of("value", value, "evidence", evidence, "from", "text");
    }

    void reply(String intent, Map<String, Object> fields) {
        response.set(
                new LinkedHashMap<>(
                        Map.of(
                                "intent",
                                intent,
                                "relation",
                                "new",
                                "change_type",
                                "fill",
                                "fields",
                                fields)));
    }

    @Test
    void routesOnceAndKeepsActionsLocal() {
        reply(
                "mobile.topup",
                Map.of(
                        "phone_number",
                        List.of(candidate("0981234567", "0981234567")),
                        "amount",
                        List.of(candidate(50000, "50k"))));
        var result = router.process("demo-alice", "t", text("Nạp 50k cho 0981234567"), null, null);
        assertThat(result.phase()).isEqualTo(ChatPhase.ENOUGH_INFO);
        assertThat(result.blocks()).anyMatch(b -> b instanceof ChatBlock.TopupSlip);
        assertThat(calls).hasValue(1);
        var action =
                new ActionInput(
                        ActionType.EDIT_DRAFT,
                        result.draft().draftId(),
                        result.draft().version(),
                        null,
                        new DraftChanges(null, null, 100000L, null, null, null));
        var edited =
                router.process(
                        "demo-alice",
                        "t2",
                        new MessageRequest("edit", MessageType.ACTION, null, "vi", null, action),
                        result.draft(),
                        null);
        assertThat(edited.draft().amount()).isEqualTo(100000L);
        assertThat(calls).hasValue(1);
    }

    @Test
    void explicitSwitchCreatesANewDraftAndClosesTheOldOne() {
        reply("transfer.domestic", Map.of("amount", List.of(candidate(50000, "50k"))));
        var old = router.process("demo-alice", "t", text("Chuyển mẹ 50k"), null, null);
        reply(
                "mobile.topup",
                Map.of("phone_number", List.of(candidate("0981234567", "0981234567"))));
        var next =
                router.process("demo-alice", "t2", text("Nạp cho 0981234567"), old.draft(), null);
        assertThat(next.closeDraft()).isTrue();
        assertThat(next.draft().draftId()).isNotEqualTo(old.draft().draftId());
        assertThat(next.draft()).isInstanceOf(MobileTopupDraft.class);
    }

    @Test
    void otherRelationOnAnExplicitNewIntentStartsThatTask() {
        reply(
                "mobile.topup",
                Map.of("phone_number", List.of(candidate("0981234567", "0981234567"))));
        var old = router.process("demo-alice", "t", text("Nạp cho 0981234567"), null, null);
        reply("transfer.domestic", Map.of("amount", List.of(candidate(500000, "500k"))));
        response.get().put("relation", "other");
        var switched =
                router.process("demo-alice", "t2", text("Chuyển mẹ 500k"), old.draft(), null);
        assertThat(switched.draft()).isNotNull();
        assertThat(switched.draft().amount()).isEqualTo(500000L);
        assertThat(switched.closeDraft()).isTrue();
        reply("transfer.domestic", Map.of("amount", List.of(candidate(50000, "50k"))));
        var misclassified = router.process("demo-alice", "t3", text("50k"), old.draft(), null);
        assertThat(misclassified.draft()).isEqualTo(old.draft());
        assertThat(misclassified.closeDraft()).isFalse();
    }

    @Test
    void validQrStillFallsBackAfterAiFailureWhileTopupIsActive() {
        reply("mobile.topup", Map.of());
        var old =
                router.process("demo-alice", "initial", text("Nạp điện thoại"), null, null).draft();
        calls.set(0);
        var failedAi =
                new AiClient(json, fixtures, "http://localhost:1", "demo", 50) {
                    @Override
                    public Answer understand(
                            String t, MessageRequest i, TaskDraft d, VietQrDecoder.Decoded q) {
                        calls.incrementAndGet();
                        return new Answer(null, "AI_TIMEOUT");
                    }
                };
        var processor =
                new ChatTurnProcessor(
                        fixtures,
                        failedAi,
                        new TransferProcessor(fixtures),
                        new MobileTopupProcessor(fixtures));
        var image =
                new MessageRequest(
                        "image",
                        MessageType.IMAGE,
                        null,
                        "vi",
                        new ImageInput("image/png", "fixture"),
                        null);
        var qr = new VietQrDecoder.Decoded("970436", "0123456789", 500000L, null, false);
        var result = processor.process("demo-alice", "qr", image, old, qr);
        assertThat(calls).hasValue(1);
        assertThat(((TransferDraft) result.draft()).account()).isEqualTo("0123456789");
        assertThat(result.closeDraft()).isTrue();
        reply("unknown", Map.of());
        var unknown = router.process("demo-alice", "qr-unknown", image, old, qr);
        assertThat(((TransferDraft) unknown.draft()).account()).isEqualTo("0123456789");
        assertThat(unknown.closeDraft()).isTrue();
    }

    @Test
    void misclassifiedTopupAndMixedPaymentIntentsDoNotCreateATransfer() {
        reply(
                "transfer.domestic",
                Map.of("account_no", List.of(candidate("0981234567", "0981234567"))));
        assertThat(
                        router.process(
                                        "demo-alice",
                                        "t",
                                        text("Nạp 50k cho 0981234567"),
                                        null,
                                        null)
                                .draft())
                .isNull();
        reply("mobile.topup", Map.of());
        response.get()
                .put(
                        "secondary",
                        List.of(Map.of("intent", "transfer.domestic", "query", "Chuyển mẹ 50k")));
        assertThat(
                        router.process(
                                        "demo-alice",
                                        "t",
                                        text("Nạp 50k và chuyển mẹ 50k"),
                                        null,
                                        null)
                                .draft())
                .isNull();
        assertThat(router.process("demo-alice", "t", text("50k"), null, null).draft()).isNull();
    }
}
