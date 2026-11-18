package vn.sacompay.chat.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.sacompay.chat.ai.dto.*;

class AiApiModelsTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void answerRequestContainsOnlyDocumentedKeysAndKeepsHistoryShape() throws Exception {
        var request =
                AnswerModels.Request.builder()
                        .request_id("req-answer")
                        .question("Phí chuyển tiền là bao nhiêu?")
                        .passages(
                                List.of(
                                        AnswerModels.Passage.builder()
                                                .passage_id("kb:fee")
                                                .title("Phí")
                                                .text("Miễn phí")
                                                .build()))
                        .history(
                                List.of(
                                        new AnswerModels.HistoryTurn(
                                                "user", "Còn chuyển liên ngân hàng?")))
                        .language("vi")
                        .build();
        var tree = json.readTree(json.writeValueAsString(request));
        assertThat(tree.has("schema_version")).isFalse();
        assertThat(tree.has("turn_id")).isFalse();
        assertThat(tree.path("history").get(0).size()).isEqualTo(2);
        assertThat(tree.path("passages").get(0).path("text").textValue()).isEqualTo("Miễn phí");
        assertThat(json.treeToValue(tree, AnswerModels.Request.class)).isEqualTo(request);
    }

    @Test
    void summarizeUsesDocumentedTurnShapeWithoutInventingRootFields() throws Exception {
        var request =
                SummarizeModels.Request.builder()
                        .request_id("req-summary")
                        .purpose("history")
                        .turns(
                                List.of(
                                        SummarizeModels.Turn.builder()
                                                .role("assistant")
                                                .text("Bạn muốn chuyển bao nhiêu?")
                                                .draft_summary("Phiếu v1 thiếu số tiền")
                                                .build()))
                        .build();
        var tree = json.readTree(json.writeValueAsString(request));
        assertThat(tree.size()).isEqualTo(3);
        assertThat(tree.has("schema_version")).isFalse();
        assertThat(tree.path("turns").get(0).has("image_id")).isFalse();
        assertThat(json.treeToValue(tree, SummarizeModels.Request.class)).isEqualTo(request);
    }

    @Test
    void responseMetadataAndErrorsDeserializeWithoutLosingExactCost() throws Exception {
        var answer =
                json.readValue(
                        """
                {"grounded":true,"answer":"Miễn phí","used_passage_ids":["kb:fee"],
                 "meta":{"prompt_version":"answer.v4","cost_usd":0.000012345678901234,
                         "tokens":{"input":20,"output":5},"future":true},"future":true}
                """,
                        AnswerModels.Response.class);
        assertThat(answer.meta().cost_usd().toPlainString()).isEqualTo("0.000012345678901234");
        assertThat(answer.used_passage_ids()).containsExactly("kb:fee");
        var summary =
                json.readValue(
                        "{\"summary\":\"Khách đang bổ sung số tiền\",\"meta\":{\"prompt_version\":\"summary.v1\"}}",
                        SummarizeModels.Response.class);
        assertThat(summary.summary()).isEqualTo("Khách đang bổ sung số tiền");
        var error =
                json.readValue(
                        "{\"error\":{\"code\":\"AI_TIMEOUT\",\"message\":\"timeout\",\"retryable\":true,\"request_id\":\"req-summary\"}}",
                        AiErrorResponse.class);
        assertThat(error.error().retryable()).isTrue();
        assertThat(error.error().request_id()).isEqualTo("req-summary");
    }
}
