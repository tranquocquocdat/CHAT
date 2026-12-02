package io.marketplace.services.chat.model.ai;

import java.util.List;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/** Candidates for transfer.domestic. None of these values is verified yet. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record TransferAiFields(
        List<UnderstandResponse.Candidate<String>> bank,
        List<UnderstandResponse.Candidate<String>> accountNo,
        List<UnderstandResponse.Candidate<Long>> amount,
        List<UnderstandResponse.Candidate<String>> reference) {}
