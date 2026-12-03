package io.marketplace.services.chat.model.ai;

import io.marketplace.services.chat.model.ai.response.component.AiResponseCandidate;
import java.util.List;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/** Candidates for transfer.domestic. None of these values is verified yet. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record TransferAiFields(
        List<AiResponseCandidate<String>> bank,
        List<AiResponseCandidate<String>> accountNo,
        List<AiResponseCandidate<Long>> amount,
        List<AiResponseCandidate<String>> reference) {}
