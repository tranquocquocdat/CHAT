package vn.sacompay.chat.model;

import com.fasterxml.jackson.annotation.*;

import lombok.*;
import lombok.experimental.Accessors;

import vn.sacompay.chat.support.ChatPhase;

import java.util.List;

@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Accessors(fluent = true)
@JsonAutoDetect(
        fieldVisibility = JsonAutoDetect.Visibility.ANY,
        getterVisibility = JsonAutoDetect.Visibility.NONE,
        isGetterVisibility = JsonAutoDetect.Visibility.NONE)
@JsonIgnoreProperties(ignoreUnknown = true)
public class DraftProgress {
    @JsonProperty("_phase")
    @Builder.Default
    private ChatPhase phase = ChatPhase.NEED_INFO;

    @JsonProperty("missing_fields")
    @Builder.Default
    private List<String> missingFields = List.of();

    @JsonProperty("field_states")
    @Builder.Default
    private FieldStates fieldStates = FieldStates.empty();

    @JsonProperty("_last_question")
    private String lastQuestion;

    @JsonProperty("_policy_code")
    private String policyCode;

    @JsonProperty("_policy_field")
    private String policyField;

    public DraftProgress copy() {
        return toBuilder()
                .missingFields(missingFields == null ? List.of() : List.copyOf(missingFields))
                .build();
    }
}
