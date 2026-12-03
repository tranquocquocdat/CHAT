package io.marketplace.services.chat.model.ai;

import io.marketplace.services.chat.model.ai.response.component.AiResponseCandidate;
import java.util.List;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/** Candidates for mobile.topup. Provider, fee and source account are not AI fields. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record TopupAiFields(
        List<AiResponseCandidate<String>> phoneNumber, List<AiResponseCandidate<Long>> amount) {}
