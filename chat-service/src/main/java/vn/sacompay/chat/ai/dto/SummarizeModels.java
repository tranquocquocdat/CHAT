package vn.sacompay.chat.ai.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import lombok.Builder;

/** DTOs from AI specification v6 section 7.1; transport integration is a later milestone. */
public final class SummarizeModels {
    public static final String PATH = "/internal/ai/v1/summarize";

    private SummarizeModels() {}

    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Request(
            String request_id, String purpose, List<Turn> turns, String previous_summary) {}

    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Turn(String role, String text, String image_id, String draft_summary) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Response(String summary, AiResponseMeta meta) {}
}
