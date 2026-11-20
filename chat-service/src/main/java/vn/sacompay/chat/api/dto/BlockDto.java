package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * Sealed interface for polymorphic block types.
 * Uses Jackson annotations for proper JSON serialization.
 */
@JsonTypeInfo(
    use = JsonTypeInfo.Id.NAME,
    include = JsonTypeInfo.As.PROPERTY,
    property = "type"
)
@JsonSubTypes({
    @JsonSubTypes.Type(value = TextBlockDto.class, name = "text"),
    @JsonSubTypes.Type(value = TransferDraftBlockDto.class, name = "transfer_draft"),
    @JsonSubTypes.Type(value = NoticeBlockDto.class, name = "notice"),
    @JsonSubTypes.Type(value = OptionListBlockDto.class, name = "option_list")
})
public sealed interface BlockDto 
    permits TextBlockDto, TransferDraftBlockDto, NoticeBlockDto, OptionListBlockDto {
    
    String type();
}
