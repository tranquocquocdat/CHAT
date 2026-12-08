package io.marketplace.services.chat.service;

import io.marketplace.services.chat.client.storage.ImageContent;
import io.marketplace.services.chat.client.storage.ImageStorageClient;
import io.marketplace.services.chat.client.storage.StoredImage;
import io.marketplace.services.chat.config.ChatConfiguration;
import io.marketplace.services.chat.config.ImageStorageProperties;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class ImageStorageService {
    private final ImageStorageClient imageStorageClient;
    private final ExecutorService imageStorageExecutor;
    private final ImageStorageProperties imageStorageProperties;
    private final ChatConfiguration chatConfiguration;

    public CompletableFuture<StoredImage> storeAsync(
            String chatId, String messageId, String mediaType, byte[] imageBytes) {
        if (!imageStorageProperties.enabled()) {
            return CompletableFuture.completedFuture(null);
        }
        return CompletableFuture.supplyAsync(
                        () -> imageStorageClient.store(chatId, messageId, mediaType, imageBytes),
                        imageStorageExecutor)
                .orTimeout(chatConfiguration.imageStorageTimeoutMs(), TimeUnit.MILLISECONDS);
    }

    public ImageContent read(String chatId, String messageId, String mediaType) {
        return imageStorageClient.read(chatId, messageId, mediaType);
    }
}
