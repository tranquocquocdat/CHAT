package vn.sacompay.chat.api.dto;

import lombok.Builder;

import java.util.List;
import java.util.Map;

/**
 * Active draft information.
 */
@Builder
public record ActiveDraftDto(
    String draftId,
    int version,
    String status,
    Map<String, Object> content,
    List<String> missingFields
) {}
