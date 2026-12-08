package io.marketplace.services.chat.client.storage;

public interface ImageStorageClient {
    StoredImage store(String chatId, String messageId, String mediaType, byte[] contents);

    ImageContent read(String chatId, String messageId, String mediaType);
}
