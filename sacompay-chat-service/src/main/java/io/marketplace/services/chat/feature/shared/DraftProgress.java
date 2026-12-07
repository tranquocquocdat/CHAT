package io.marketplace.services.chat.feature.shared;

import com.fasterxml.jackson.annotation.*;

import lombok.*;
import lombok.experimental.Accessors;

import java.util.List;

/** Minimal continuation context; all other eligibility is recalculated. */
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
    @JsonProperty("missing_fields")
    @Builder.Default
    private List<String> missingFields = List.of();

    @JsonProperty("_last_question")
    private String lastQuestion;

    public DraftProgress copy() {
        return toBuilder()
                .missingFields(missingFields == null ? List.of() : List.copyOf(missingFields))
                .build();
    }
}
