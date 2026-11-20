package vn.sacompay.chat.api.dto;

import lombok.Builder;

import java.util.List;

/**
 * Option list block for presenting choices to user.
 */
@Builder
public record OptionListBlockDto(
    String question,
    List<OptionDto> options
) implements BlockDto {
    @Override
    public String type() {
        return "option_list";
    }
}
