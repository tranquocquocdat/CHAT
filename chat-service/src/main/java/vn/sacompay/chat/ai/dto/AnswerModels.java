package vn.sacompay.chat.ai.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import lombok.Builder;

/**
 * DTOs from AI specification v6 section 7.2. No answer HTTP client is enabled in the draft demo.
 */
public final class AnswerModels {
    public static final String PATH = "/internal/ai/v1/answer";

    private AnswerModels() {}

    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Request(
            Integer schema_version,
            String request_id,
            String turn_id,
            String question,
            List<Passage> passages,
            List<HistoryTurn> history,
            String language) {}

    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Passage(String passage_id, String title, String heading, String text) {}

    public record HistoryTurn(String role, String text) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Response(
            boolean grounded, String answer, List<String> used_passage_ids, AiResponseMeta meta) {}
}
