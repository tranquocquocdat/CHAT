package vn.sacompay.chat.api.dto;

import lombok.Builder;

/**
 * Notice block for displaying system messages or alerts.
 */
@Builder
public record NoticeBlockDto(
    String code,
    String message,
    String severity
) implements BlockDto {
    @Override
    public String type() {
        return "notice";
    }
}
