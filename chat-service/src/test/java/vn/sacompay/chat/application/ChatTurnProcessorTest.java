package vn.sacompay.chat.application;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.topup.MobileTopupProcessor;
import vn.sacompay.chat.transfer.TransferProcessor;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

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
                        Map<String, Object> input,
                        Map<String, Object> draft,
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

    Map<String, Object> text(String text) {
        return Map.of("type", "TEXT", "text", text);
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
        assertThat(result.phase()).isEqualTo("ENOUGH_INFO");
        assertThat(result.blocks()).anyMatch(b -> "topup_draft".equals(b.get("type")));
        assertThat(calls).hasValue(1);
        var edited =
                router.process(
                        "demo-alice",
                        "t2",
                        Map.of(
                                "type",
                                "ACTION",
                                "action",
                                Map.of(
                                        "type",
                                        "EDIT_DRAFT",
                                        "draft_id",
                                        result.draft().get("draft_id"),
                                        "version",
                                        result.draft().get("version"),
                                        "changes",
                                        Map.of("amount", 100000))),
                        result.draft(),
                        null);
        assertThat(edited.draft().get("amount")).isEqualTo(100000L);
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
        assertThat(next.draft().get("draft_id")).isNotEqualTo(old.draft().get("draft_id"));
        assertThat(next.draft()).doesNotContainKey("target_account");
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
        assertThat(switched.draft().get("amount")).isEqualTo(500000L);
        assertThat(switched.closeDraft()).isTrue();
        reply("transfer.domestic", Map.of("amount", List.of(candidate(50000, "50k"))));
        var misclassified = router.process("demo-alice", "t3", text("50k"), old.draft(), null);
        assertThat(misclassified.draft()).isEqualTo(old.draft());
        assertThat(misclassified.closeDraft()).isFalse();
    }

    @Test
    void validQrStillFallsBackAfterAiFailureWhileTopupIsActive() {
        var old =
                Map.<String, Object>of(
                        "_task_type",
                        "mobile.topup",
                        "task_type",
                        "mobile.topup",
                        "draft_id",
                        "old",
                        "version",
                        1,
                        "status",
                        "PENDING_INPUT");
        var failedAi =
                new AiClient(json, fixtures, "http://localhost:1", "demo", 50) {
                    @Override
                    public Answer understand(
                            String t,
                            Map<String, Object> i,
                            Map<String, Object> d,
                            VietQrDecoder.Decoded q) {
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
        var result =
                processor.process(
                        "demo-alice",
                        "qr",
                        Map.of("type", "IMAGE", "image", Map.of()),
                        old,
                        new VietQrDecoder.Decoded("970436", "0123456789", 500000L, null, false));
        assertThat(calls).hasValue(1);
        assertThat(result.draft().get("target_account")).isEqualTo("0123456789");
        assertThat(result.closeDraft()).isTrue();
        reply("unknown", Map.of());
        var unknown =
                router.process(
                        "demo-alice",
                        "qr-unknown",
                        Map.of("type", "IMAGE", "image", Map.of()),
                        old,
                        new VietQrDecoder.Decoded("970436", "0123456789", 500000L, null, false));
        assertThat(unknown.draft().get("target_account")).isEqualTo("0123456789");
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
