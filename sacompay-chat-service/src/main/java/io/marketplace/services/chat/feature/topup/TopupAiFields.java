package io.marketplace.services.chat.feature.topup;

import io.marketplace.services.chat.client.ai.response.component.AiResponseCandidate;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record TopupAiFields(
        List<AiResponseCandidate<String>> phoneNumber, List<AiResponseCandidate<Long>> amount) {}
