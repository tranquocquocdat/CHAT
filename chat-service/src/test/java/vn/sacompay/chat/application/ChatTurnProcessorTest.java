package vn.sacompay.chat.application;

import static org.assertj.core.api.Assertions.*;

import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.topup.*;
import vn.sacompay.chat.transfer.*;

class ChatTurnProcessorTest {
    final Json json = new Json(new ObjectMapper());
    final Fixtures fixtures = new Fixtures("sacompay");
    final AtomicReference<AiClient.Answer> response = new AtomicReference<>();
    final AtomicReference<MessageRequest> received = new AtomicReference<>();
    final AtomicInteger calls = new AtomicInteger();
    final AiClient ai =
            new AiClient(json, "http://127.0.0.1:1", "demo", 50) {
                @Override
                public Answer understand(String turn, MessageRequest input, TaskDraft draft) {
                    calls.incrementAndGet();
                    received.set(input);
                    return response.get();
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

    void reply(String intent, String relation, Map<String, Object> fields) {
        var body =
                json.mapper.convertValue(
                        Map.of(
                                "schema_version",
                                1,
                                "intent",
                                intent,
                                "relation",
                                relation,
                                "change_type",
                                "fill",
                                "fields",
                                fields),
                        UnderstandResponse.class);
        response.set(new AiClient.Answer(body, null));
    }

    @Test
    void routesOneAiCallAndKeepsFormEditsLocal() {
        reply(
                "mobile.topup",
                "new",
                Map.of(
                        "phone_number", List.of(candidate("0981234567", "0981234567")),
                        "amount", List.of(candidate(50000, "50k"))));
        var result = router.process("demo-alice", "t", text("Nạp 50k cho 0981234567"), null);
        assertThat(result.draft()).isInstanceOf(MobileTopupDraft.class);
        assertThat(result.draft().status()).isEqualTo(DraftStatus.PENDING_CONFIRM.name());
        assertThat(calls).hasValue(1);
        var action =
                new ActionInput(
                        ActionType.EDIT_DRAFT,
                        result.draft().draftId(),
                        result.draft().version(),
                        new DraftChanges(null, null, 100000L, null, null, null));
        var edited =
                router.process(
                        "demo-alice",
                        "edit",
                        new MessageRequest("edit", MessageType.ACTION, null, "vi", null, action),
                        result.draft());
        assertThat(edited.draft().amount()).isEqualTo(100000L);
        assertThat(calls).hasValue(1);
    }

    @Test
    void aiIntentControlsRoutingWithoutTextHeuristics() {
        reply("transfer.domestic", "new", Map.of());
        var result = router.process("demo-alice", "t", text("Nạp điện thoại"), null);
        assertThat(result.draft()).isInstanceOf(TransferDraft.class);
    }

    @Test
    void switchingTasksCreatesNewDraftAndClosesPrevious() {
        reply("transfer.domestic", "new", Map.of());
        var previous = router.process("demo-alice", "t", text("Chuyển tiền"), null).draft();
        reply("mobile.topup", "new", Map.of());
        var next = router.process("demo-alice", "t2", text("Nạp điện thoại"), previous);
        assertThat(next.draft()).isInstanceOf(MobileTopupDraft.class);
        assertThat(next.draft().draftId()).isNotEqualTo(previous.draftId());
        assertThat(next.closeDraft()).isTrue();
    }

    @Test
    void unknownOrUnrelatedResponseKeepsCurrentDraft() {
        reply("mobile.topup", "new", Map.of());
        var previous = router.process("demo-alice", "t", text("Nạp điện thoại"), null).draft();
        reply("unknown", "other", Map.of());
        assertThat(router.process("demo-alice", "t2", text("Xin chào"), previous).draft())
                .isSameAs(previous);
        reply("transfer.domestic", "other", Map.of());
        assertThat(router.process("demo-alice", "t3", text("Tin khác"), previous).draft())
                .isSameAs(previous);
    }

    @Test
    void sendsOriginalImageOnceAndPreservesDraftOnAiFailureWithoutFallback() {
        reply("mobile.topup", "new", Map.of());
        var previous = router.process("demo-alice", "t", text("Nạp điện thoại"), null).draft();
        var image =
                new MessageRequest(
                        "image",
                        MessageType.IMAGE,
                        null,
                        "vi",
                        new ImageInput("image/png", "original-image"),
                        null);
        calls.set(0);
        response.set(new AiClient.Answer(null, ErrorCode.AI_TIMEOUT));
        var result = router.process("demo-alice", "image", image, previous);
        assertThat(calls).hasValue(1);
        assertThat(received).hasValue(image);
        assertThat(result.draft()).isSameAs(previous);
        assertThat(result.closeDraft()).isFalse();
        assertThat(result.text()).contains("Chưa phân tích");
    }

    @Test
    void unsuccessfulImageAnalysisDoesNotUseExtractedFields() {
        var body =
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
        var input =
                new MessageRequest(
                        "image",
                        MessageType.IMAGE,
                        "50k",
                        "vi",
                        new ImageInput("image/png", "image"),
                        null);
        var result = router.process("demo-alice", "image", input, null);
        assertThat(result.draft()).isNull();
        assertThat(result.text()).contains("Chưa đọc được ảnh");
        assertThat(calls).hasValue(1);
    }
}
