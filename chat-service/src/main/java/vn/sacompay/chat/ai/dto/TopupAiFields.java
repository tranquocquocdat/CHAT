package vn.sacompay.chat.ai.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.List;

/** Candidates for mobile.topup. Provider, fee and source account are not AI fields. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record TopupAiFields(
        List<UnderstandResponse.Candidate<String>> phoneNumber,
        List<UnderstandResponse.Candidate<Long>> amount) {}
