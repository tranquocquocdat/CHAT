package vn.sacompay.chat.ai.dto;

import com.fasterxml.jackson.annotation.*;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.*;

/** Azure extraction result. Business decisions stay in Chat. */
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
        Meta meta) {
    public UnderstandResponse {
        fields = fields == null ? CandidateFields.empty() : fields;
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

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Candidate<T>(T value, String evidence, String from) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record CandidateFields(
            List<Candidate<String>> bank,
            List<Candidate<String>> accountNo,
            List<Candidate<String>> phoneNumber,
            List<Candidate<Long>> amount,
            List<Candidate<String>> reference) {
        public CandidateFields {
            bank = copy(bank);
            accountNo = copy(accountNo);
            phoneNumber = copy(phoneNumber);
            amount = copy(amount);
            reference = copy(reference);
        }

        private static <T> List<Candidate<T>> copy(List<Candidate<T>> value) {
            return value == null ? List.of() : List.copyOf(value);
        }

        public static CandidateFields empty() {
            return new CandidateFields(null, null, null, null, null);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Safety(boolean prompt_attack, String location) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Image(
            String status, String description, String qrStatus, QrTransfer qrTransfer) {}

    /** QR result returned by Azure, never decoded or repaired by Chat. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record QrTransfer(String bankBin, String accountNo, Long amount, String reference) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Meta(String prompt_version) {}
}
