package vn.sacompay.chat.ai.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.List;

/** Candidates for transfer.domestic. None of these values is verified yet. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record TransferAiFields(
        List<UnderstandResponse.Candidate<String>> bank,
        List<UnderstandResponse.Candidate<String>> accountNo,
        List<UnderstandResponse.Candidate<Long>> amount,
        List<UnderstandResponse.Candidate<String>> reference) {}
