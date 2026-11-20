package vn.sacompay.chat.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import vn.sacompay.chat.support.MessageType;

/**
 * Request DTO for sending a message.
 * Replaces Map<String, Object> with type-safe structure.
 */
@Builder
public record SendMessageRequest(
    @NotBlank(message = "client_msg_id is required")
    @Pattern(regexp = "[A-Za-z0-9._:-]{1,128}", message = "client_msg_id must be alphanumeric with ._:- and max 128 chars")
    String clientMsgId,
    
    @NotNull(message = "type is required")
    MessageType type,
    
    @Size(max = 500, message = "text must not exceed 500 characters")
    String text,
    
    @Pattern(regexp = "vi|en", message = "language must be 'vi' or 'en'")
    String language,
    
    @Valid
    ImageData image,
    
    @Valid
    ActionData action
) {
    /**
     * Compact constructor with validation.
     * Ensures message has required data for its type.
     */
    public SendMessageRequest {
        if (type == MessageType.TEXT && (text == null || text.isBlank())) {
            throw new IllegalArgumentException("TEXT message requires non-blank text");
        }
        if (type == MessageType.IMAGE && image == null) {
            throw new IllegalArgumentException("IMAGE message requires image data");
        }
        if (type == MessageType.ACTION && action == null) {
            throw new IllegalArgumentException("ACTION message requires action data");
        }
    }
}
