package vn.sacompay.chat.api.dto;

import lombok.Builder;

/**
 * Text block for displaying plain text messages.
 */
@Builder
public record TextBlockDto(String content) implements BlockDto {
    @Override
    public String type() {
        return "text";
    }
}
