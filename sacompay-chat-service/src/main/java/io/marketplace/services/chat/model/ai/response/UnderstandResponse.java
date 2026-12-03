package io.marketplace.services.chat.model.ai.response;

import jakarta.validation.constraints.*;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;

import io.marketplace.services.chat.model.ai.response.component.AiResponseSafety;
import io.marketplace.services.chat.model.ai.response.component.AiResponseMeta;
import io.marketplace.services.chat.model.ai.response.component.AiResponseImage;
import io.marketplace.services.chat.model.ai.response.component.AiResponseCandidateFields;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Objects;

/** Azure extraction result. Business decisions stay in Chat. */
@JsonIgnoreProperties(ignoreUnknown = true)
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
        @NotNull @Valid AiResponseMeta meta) {
    public UnderstandResponse {
        fields = fields == null ? AiResponseCandidateFields.empty() : fields;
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
}
