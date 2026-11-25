package vn.sacompay.chat.ai.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.List;

/** The strict business understand request shared by both configured providers. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record UnderstandRequest(
        int schemaVersion,
        String requestId,
        String turnId,
        String language,
        List<String> intentsEnabled,
        Message message,
        TaskState taskState,
        History history) {
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Message(String text, Image image) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Image(
            String imageId,
            String mediaType,
            @JsonInclude(JsonInclude.Include.NON_NULL) String dataBase64,
            List<Qr> qr) {
        public Image withoutData() {
            return new Image(imageId, mediaType, null, qr);
        }
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Qr(
            String kind,
            boolean crcValid,
            int index,
            @JsonProperty("static") boolean isStatic,
            String accountType,
            ParsedQr parsed) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ParsedQr(
            String bankBin, String bankName, String accountNo, Long amount, String reference) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record TaskState(
            String taskType,
            int draftVersion,
            String status,
            String phase,
            TaskFields fields,
            List<String> missing,
            LastQuestion lastQuestion) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TaskFields(
            FieldState bank,
            FieldState accountNo,
            FieldState amount,
            FieldState reference,
            FieldState phoneNumber) {}

    public record FieldState(String state) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record LastQuestion(
            List<String> askedFields, String text, List<QuestionOption> options) {}

    public record QuestionOption(int index, String label, String ref) {}

    public record History(String summary, List<HistoryTurn> turns) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record HistoryTurn(String role, String text, String imageId, String draftSummary) {}
}
