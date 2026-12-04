package io.marketplace.services.chat.feature.topup.dto;

import io.marketplace.services.chat.client.ai.response.component.AiResponseCandidate;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.List;

/** Candidates for mobile.topup. Provider, fee and source account are not AI fields. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record TopupAiFields(
        List<AiResponseCandidate<String>> phoneNumber, List<AiResponseCandidate<Long>> amount) {}
