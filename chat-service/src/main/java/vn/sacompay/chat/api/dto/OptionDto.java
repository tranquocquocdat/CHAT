package vn.sacompay.chat.api.dto;

import lombok.Builder;

/**
 * Single option in an option list.
 */
@Builder
public record OptionDto(
    String ref,
    String label,
    String description
) {}
