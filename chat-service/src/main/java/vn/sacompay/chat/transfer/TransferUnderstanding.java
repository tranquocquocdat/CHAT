package vn.sacompay.chat.transfer;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Chat's interpretation model. Candidates remain unverified until TransferProcessor checks them.
 */
public record TransferUnderstanding(
        int schemaVersion,
        String requestId,
        String intent,
        String relation,
        String changeType,
        String language,
        Map<String, List<Candidate>> fields,
        Safety safety,
        Image image,
        String promptVersion,
        Objection objection) {

    public TransferUnderstanding {
        var copy = new LinkedHashMap<String, List<Candidate>>();
        if (fields != null) fields.forEach((key, values) -> copy.put(key, List.copyOf(values)));
        fields = Map.copyOf(copy);
    }

    public record Candidate(Object value, String evidence, String from) {
        public String textValue() {
            return Objects.toString(value, "");
        }

        public Long amountValue() {
            if (!(value instanceof Number)) return null;
            try {
                return new BigDecimal(value.toString()).longValueExact();
            } catch (ArithmeticException | NumberFormatException e) {
                return null;
            }
        }
    }

    public record Safety(boolean promptAttack, String location) {}

    public record Image(String status, String description) {}

    public record Objection(String field, String claim, String evidence) {}

    public List<Candidate> candidates(String field) {
        return fields.getOrDefault(field, List.of());
    }

    public boolean promptAttack() {
        return safety != null && safety.promptAttack();
    }

    public String imageStatus() {
        return image == null ? "" : Objects.toString(image.status(), "");
    }

    public String imageDescription() {
        return image == null ? "" : Objects.toString(image.description(), "");
    }

    public TransferUnderstanding withFields(Map<String, List<Candidate>> values) {
        return new TransferUnderstanding(
                schemaVersion,
                requestId,
                intent,
                relation,
                changeType,
                language,
                values,
                safety,
                image,
                promptVersion,
                objection);
    }

    public TransferUnderstanding withoutImage() {
        return new TransferUnderstanding(
                schemaVersion,
                requestId,
                intent,
                relation,
                changeType,
                language,
                fields,
                safety,
                null,
                promptVersion,
                objection);
    }
}
