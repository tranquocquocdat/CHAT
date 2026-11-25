package vn.sacompay.chat.ai.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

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
        CandidateFields fields,
        Safety safety,
        Image image,
        Meta meta,
        Objection objection,
        List<Secondary> secondary) {
    public UnderstandResponse {
        fields = fields == null ? CandidateFields.empty() : fields;
        secondary = secondary == null ? List.of() : List.copyOf(secondary);
    }

    public UnderstandResponse(
            int schema_version,
            String request_id,
            String intent,
            String relation,
            String change_type,
            String language,
            CandidateFields fields,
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

    public List<? extends Candidate<?>> candidates(String field) {
        return fields.candidates(field);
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

    public UnderstandResponse withFields(CandidateFields values) {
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
    public record Candidate<T>(T value, String evidence, String from) {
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
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record CandidateFields(
            List<Candidate<String>> bank,
            List<Candidate<String>> accountNo,
            List<Candidate<String>> phoneNumber,
            List<Candidate<Long>> amount,
            List<Candidate<String>> reference,
            List<Candidate<String>> recipientNameOnImage) {
        public CandidateFields {
            bank = copy(bank);
            accountNo = copy(accountNo);
            phoneNumber = copy(phoneNumber);
            amount = copy(amount);
            reference = copy(reference);
            recipientNameOnImage = copy(recipientNameOnImage);
        }

        private static <T> List<Candidate<T>> copy(List<Candidate<T>> values) {
            return values == null ? List.of() : List.copyOf(values);
        }

        public static CandidateFields empty() {
            return new CandidateFields(null, null, null, null, null, null);
        }

        public List<? extends Candidate<?>> candidates(String field) {
            return switch (field) {
                case "bank" -> bank;
                case "account_no" -> accountNo;
                case "phone_number" -> phoneNumber;
                case "amount" -> amount;
                case "reference" -> reference;
                case "recipient_name_on_image" -> recipientNameOnImage;
                default -> List.of();
            };
        }

        public CandidateFields with(String field, List<? extends Candidate<?>> values) {
            return new CandidateFields(
                    "bank".equals(field) ? texts(values) : bank,
                    "account_no".equals(field) ? texts(values) : accountNo,
                    "phone_number".equals(field) ? texts(values) : phoneNumber,
                    "amount".equals(field) ? amounts(values) : amount,
                    "reference".equals(field) ? texts(values) : reference,
                    "recipient_name_on_image".equals(field) ? texts(values) : recipientNameOnImage);
        }

        public CandidateFields withoutImageCandidates() {
            return new CandidateFields(
                    textOnly(bank),
                    textOnly(accountNo),
                    textOnly(phoneNumber),
                    textOnly(amount),
                    textOnly(reference),
                    textOnly(recipientNameOnImage));
        }

        private static <T> List<Candidate<T>> textOnly(List<Candidate<T>> values) {
            return values.stream().filter(c -> !"image".equals(c.from())).toList();
        }

        private static List<Candidate<String>> texts(List<? extends Candidate<?>> values) {
            return values.stream()
                    .map(
                            c -> {
                                if (!(c.value() instanceof String value))
                                    throw new IllegalArgumentException(
                                            "Text candidate requires a string value");
                                return new Candidate<>(value, c.evidence(), c.from());
                            })
                    .toList();
        }

        private static List<Candidate<Long>> amounts(List<? extends Candidate<?>> values) {
            return values.stream()
                    .map(
                            c -> {
                                if (!(c.value() instanceof Long value))
                                    throw new IllegalArgumentException(
                                            "Amount candidate requires a long value");
                                return new Candidate<>(value, c.evidence(), c.from());
                            })
                    .toList();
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
