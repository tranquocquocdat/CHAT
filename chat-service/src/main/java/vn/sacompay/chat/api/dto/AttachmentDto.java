package vn.sacompay.chat.api.dto;

/**
 * Attachment metadata for messages with images.
 */
public record AttachmentDto(
    String type,
    String mediaType
) {}
