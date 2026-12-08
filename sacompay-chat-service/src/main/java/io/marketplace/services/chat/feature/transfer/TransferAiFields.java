package io.marketplace.services.chat.feature.transfer;

import io.marketplace.services.chat.client.ai.response.component.AiResponseCandidate;

import lombok.Builder;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@Builder
public record TransferAiFields(
        List<AiResponseCandidate<String>> bank,
        List<AiResponseCandidate<String>> accountNo,
        List<AiResponseCandidate<Long>> amount,
        List<AiResponseCandidate<String>> reference) {}
