package vn.sacompay.chat.api.dto;

import lombok.Builder;

import java.util.List;
import java.util.Map;

/**
 * Transfer draft block showing current transfer details.
 */
@Builder
public record TransferDraftBlockDto(
    DraftDto draft,
    List<String> missingFields,
    Map<String, String> fieldStates
) implements BlockDto {
    @Override
    public String type() {
        return "transfer_draft";
    }
}
