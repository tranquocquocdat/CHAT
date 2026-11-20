package vn.sacompay.chat.api.dto;

import lombok.Builder;
import vn.sacompay.chat.support.ChatPhase;
import vn.sacompay.chat.support.DraftStatus;

import java.util.List;

/**
 * Response DTO for completed turn.
 * Replaces Map<String, Object> response with type-safe structure.
 */
@Builder
public record TurnCompleteResponse(
    String chatId,
    String turnId,
    ChatPhase phase,
    DraftStatus draftStatus,
    List<BlockDto> blocks,
    MessageDto userMessage,
    MessageDto assistantMessage,
    ActiveDraftDto activeDraft,
    boolean imageEnabled
) {}
