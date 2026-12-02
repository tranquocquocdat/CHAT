package io.marketplace.services.chat.model.ai;

import java.util.List;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/** Candidates for mobile.topup. Provider, fee and source account are not AI fields. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record TopupAiFields(
        List<UnderstandResponse.Candidate<String>> phoneNumber,
        List<UnderstandResponse.Candidate<Long>> amount) {}
