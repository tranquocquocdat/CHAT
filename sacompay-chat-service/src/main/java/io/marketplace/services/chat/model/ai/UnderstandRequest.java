package io.marketplace.services.chat.model.ai;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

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
            @JsonInclude(JsonInclude.Include.NON_NULL) String dataBase64) {
        public Image withoutData() {
            return new Image(imageId, mediaType, null);
        }
    }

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
