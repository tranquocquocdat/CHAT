package vn.sacompay.chat.ai.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.*;

/** Shared AI response DTO, consumed directly by Chat before candidate verification. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UnderstandResponse(
        int schema_version,
        String request_id,
        String intent,
        String relation,
        String change_type,
        String language,
        Map<String, List<Candidate>> fields,
        Safety safety,
        Image image,
        Meta meta,
        Objection objection,
        List<Secondary> secondary) {
    public UnderstandResponse {
        var copy = new LinkedHashMap<String, List<Candidate>>();
        if (fields != null) fields.forEach((key, values) -> copy.put(key, List.copyOf(values)));
        fields = Map.copyOf(copy);
        secondary = secondary == null ? List.of() : List.copyOf(secondary);
    }

    public UnderstandResponse(
            int schema_version,
            String request_id,
            String intent,
            String relation,
            String change_type,
            String language,
            Map<String, List<Candidate>> fields,
            Safety safety,
            Image image,
            Meta meta,
            Objection objection) {
        this(
                schema_version,
                request_id,
                intent,
                relation,
                change_type,
                language,
                fields,
                safety,
                image,
                meta,
                objection,
                List.of());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Secondary(String intent, String query) {}

    public List<Candidate> candidates(String field) {
        return fields.getOrDefault(field, List.of());
    }

    /** Relation is relative to the old task; an explicit switch starts a new task. */
    public UnderstandResponse startingTask() {
        return new UnderstandResponse(
                schema_version,
                request_id,
                intent,
                "new",
                change_type,
                language,
                fields,
                safety,
                image,
                meta,
                objection,
                secondary);
    }

    public boolean promptAttack() {
        return safety != null && safety.prompt_attack();
    }

    public String imageStatus() {
        return image == null ? "" : Objects.toString(image.status(), "");
    }

    public String imageDescription() {
        return image == null ? "" : Objects.toString(image.description(), "");
    }

    public UnderstandResponse withFields(Map<String, List<Candidate>> values) {
        return new UnderstandResponse(
                schema_version,
                request_id,
                intent,
                relation,
                change_type,
                language,
                values,
                safety,
                image,
                meta,
                objection,
                secondary);
    }

    public UnderstandResponse withoutImage() {
        return new UnderstandResponse(
                schema_version,
                request_id,
                intent,
                relation,
                change_type,
                language,
                fields,
                safety,
                null,
                meta,
                objection,
                secondary);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Candidate(Object value, String evidence, String from) {
        public String textValue() {
            return Objects.toString(value, "");
        }

        public Long amountValue() {
            if (!(value instanceof Number)) return null;
            try {
                return new java.math.BigDecimal(value.toString()).longValueExact();
            } catch (ArithmeticException | NumberFormatException e) {
                return null;
            }
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Safety(boolean prompt_attack, String location) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Image(String status, String description) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Meta(String prompt_version) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Objection(String field, String claim, String evidence) {}
}
