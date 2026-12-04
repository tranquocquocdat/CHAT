package io.marketplace.services.chat.feature.transfer.dto;

import io.marketplace.services.chat.client.ai.response.component.AiResponseCandidate;

import lombok.Builder;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.List;

/** Candidates for transfer.domestic. None of these values is verified yet. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@Builder
public record TransferAiFields(
        List<AiResponseCandidate<String>> bank,
        List<AiResponseCandidate<String>> accountNo,
        List<AiResponseCandidate<Long>> amount,
        List<AiResponseCandidate<String>> reference) {}
