package io.marketplace.services.chat.client.ai.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.marketplace.services.chat.client.ai.response.component.AiResponseBankResolution;
import io.marketplace.services.chat.client.ai.response.component.AiResponseCandidateFields;
import io.marketplace.services.chat.client.ai.response.component.AiResponseImage;
import io.marketplace.services.chat.client.ai.response.component.AiResponseMeta;
import io.marketplace.services.chat.client.ai.response.component.AiResponseSafety;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import lombok.Builder;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;

@JsonIgnoreProperties(ignoreUnknown = true)
@Builder
public record UnderstandResponse(
        @JsonProperty("schema_version") @NotNull @Min(1) @Max(1) Integer schemaVersion,
        @JsonProperty("request_id") @NotBlank String requestId,
        @NotBlank String intent,
        @NotNull @Pattern(regexp = "new|continue|other") String relation,
        @JsonProperty("change_type")
                @NotNull
                @Pattern(regexp = "fill|correction|new_recipient|cancel|none")
                String changeType,
        @NotNull @Pattern(regexp = "vi|en") String language,
        @Valid AiResponseCandidateFields fields,
        @Nullable @Valid AiResponseSafety safety,
        @Nullable @Valid AiResponseImage image,
        @NotNull @Valid AiResponseMeta meta,
        @JsonProperty("bank_resolutions") @Nullable @Valid
                List<AiResponseBankResolution> bankResolutions) {
    public UnderstandResponse {
        fields = fields == null ? AiResponseCandidateFields.empty() : fields;
        bankResolutions = bankResolutions == null ? List.of() : List.copyOf(bankResolutions);
    }

    public boolean promptAttack() {
        return safety != null && safety.promptAttack();
    }

    public String imageStatus() {
        return image == null ? "" : Objects.toString(image.status(), "");
    }
}
