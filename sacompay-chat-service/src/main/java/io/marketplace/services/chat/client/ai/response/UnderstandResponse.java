package io.marketplace.services.chat.client.ai.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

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

/** Azure extraction result. Business decisions stay in Chat. */
@JsonIgnoreProperties(ignoreUnknown = true)
@Builder
public record UnderstandResponse(
        @NotNull @Min(1) @Max(1) Integer schema_version,
        @NotBlank String request_id,
        @NotBlank String intent,
        @NotNull @Pattern(regexp = "new|continue|other") String relation,
        @NotNull @Pattern(regexp = "fill|correction|new_recipient|cancel|none") String change_type,
        @NotNull @Pattern(regexp = "vi|en") String language,
        @Valid AiResponseCandidateFields fields,
        @Nullable @Valid AiResponseSafety safety,
        @Nullable @Valid AiResponseImage image,
        @NotNull @Valid AiResponseMeta meta,
        @Nullable @Valid List<AiResponseBankResolution> bank_resolutions) {
    public UnderstandResponse {
        fields = fields == null ? AiResponseCandidateFields.empty() : fields;
        bank_resolutions = bank_resolutions == null ? List.of() : List.copyOf(bank_resolutions);
    }

    public UnderstandResponse(
            Integer schema_version,
            String request_id,
            String intent,
            String relation,
            String change_type,
            String language,
            AiResponseCandidateFields fields,
            AiResponseSafety safety,
            AiResponseImage image,
            AiResponseMeta meta) {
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
                List.of());
    }

    public boolean promptAttack() {
        return safety != null && safety.prompt_attack();
    }

    public String imageStatus() {
        return image == null ? "" : Objects.toString(image.status(), "");
    }
}
