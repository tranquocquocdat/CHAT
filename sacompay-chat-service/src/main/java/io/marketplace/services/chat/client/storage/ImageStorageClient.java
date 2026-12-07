package io.marketplace.services.chat.client.storage;

/** Stores validated original image bytes; replace this adapter for object storage later. */
public interface ImageStorageClient {
    StoredImage store(String chatId, String messageId, String mediaType, byte[] contents);

    ImageContent read(String chatId, String messageId, String mediaType);
}
