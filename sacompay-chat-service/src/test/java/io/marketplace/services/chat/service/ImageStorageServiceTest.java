package io.marketplace.services.chat.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.marketplace.services.chat.client.storage.ImageStorageClient;
import io.marketplace.services.chat.client.storage.StoredImage;
import io.marketplace.services.chat.config.ChatConfiguration;
import io.marketplace.services.chat.config.ImageStorageProperties;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.concurrent.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;

class ImageStorageServiceTest {
    @Test
    void disabledModeDoesNotSubmitWorkOrCallStorage() {
        ImageStorageClient client = mock(ImageStorageClient.class);
        ExecutorService executor = mock(ExecutorService.class);
        ImageStorageService service =
                new ImageStorageService(
                        client,
                        executor,
                        new ImageStorageProperties(false, Path.of("unused")),
                        ChatConfiguration.builder().build());
        assertThat(service.storeAsync("chatId", "messageId", "image/png", new byte[] {1}).join())
                .isNull();
        verifyNoInteractions(client, executor);
    }

    @Test
    void enabledModeStartsStorageWithoutBlockingCaller() throws Exception {
        ImageStorageClient client = mock(ImageStorageClient.class);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        byte[] image = {1, 2};
        StoredImage storedImage = new StoredImage("/image-url");
        when(client.store("chatId", "messageId", "image/png", image))
                .thenAnswer(
                        call -> {
                            entered.countDown();
                            if (!release.await(3, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("Not released");
                            }
                            return storedImage;
                        });
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            ImageStorageService service =
                    new ImageStorageService(
                            client,
                            executor,
                            new ImageStorageProperties(true, Path.of("unused")),
                            ChatConfiguration.builder().build());
            CompletableFuture<StoredImage> upload =
                    service.storeAsync("chatId", "messageId", "image/png", image);
            try {
                assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();
                assertThat(upload.isDone()).isFalse();
            } finally {
                release.countDown();
            }
            assertThat(upload.get(2, TimeUnit.SECONDS)).isEqualTo(storedImage);
        }
    }
}
