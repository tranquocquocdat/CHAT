package vn.sacompay.chat.api.dto;

import lombok.Builder;
import vn.sacompay.chat.support.MessageRole;

import java.time.Instant;
import java.util.List;

/**
 * Message DTO for history and responses.
 */
@Builder
public record MessageDto(
    String messageId,
    long sequence,
    MessageRole role,
    Instant createdAt,
    String clientMsgId,
    String text,
    AttachmentDto attachment,
    List<BlockDto> blocks,
    ActiveDraftDto activeDraft
) {}
