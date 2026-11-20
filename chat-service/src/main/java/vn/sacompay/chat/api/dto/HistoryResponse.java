package vn.sacompay.chat.api.dto;

import java.util.List;

/**
 * Response DTO for message history.
 */
public record HistoryResponse(
    List<MessageDto> items,
    String nextCursor,
    boolean hasMore
) {}
