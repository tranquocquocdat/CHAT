package io.marketplace.services.chat.client.storage;

import org.springframework.http.MediaType;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

public final class LocalImageStorageClient implements ImageStorageClient {
    private final Path root;

    public LocalImageStorageClient(Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    @Override
    public StoredImage store(String chatId, String messageId, String mediaType, byte[] contents) {
        String canonicalChatId = uuid(chatId);
        String canonicalMessageId = uuid(messageId);
        String extension = extension(mediaType);
        try {
            Path storageRoot = Files.createDirectories(root).toRealPath();
            Path directory =
                    Files.createDirectories(storageRoot.resolve(canonicalChatId)).toRealPath();
            if (!directory.equals(storageRoot.resolve(canonicalChatId))) {
                throw new IOException("Image directory must not alias another location.");
            }
            Path target = directory.resolve(canonicalMessageId + extension);
            Path temporary = Files.createTempFile(directory, "upload-", ".tmp");
            try {
                Files.write(temporary, contents);
                Files.move(
                        temporary,
                        target,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
            return new StoredImage(
                    "/sami/v1/chats/"
                            + canonicalChatId
                            + "/messages/"
                            + canonicalMessageId
                            + "/image");
        } catch (IOException error) {
            throw new UncheckedIOException("Could not store chat image.", error);
        }
    }

    @Override
    public ImageContent read(String chatId, String messageId, String mediaType) {
        String canonicalChatId = uuid(chatId);
        String canonicalMessageId = uuid(messageId);
        try {
            Path storageRoot = root.toRealPath();
            Path directory = storageRoot.resolve(canonicalChatId).toRealPath();
            Path target = directory.resolve(canonicalMessageId + extension(mediaType)).toRealPath();
            if (!directory.equals(storageRoot.resolve(canonicalChatId))
                    || !target.equals(
                            directory.resolve(canonicalMessageId + extension(mediaType)))) {
                throw new IOException("Image path must not alias another location.");
            }
            return new ImageContent(Files.readAllBytes(target), mediaType);
        } catch (IOException error) {
            throw new UncheckedIOException("Could not read chat image.", error);
        }
    }

    private static String extension(String mediaType) {
        return switch (mediaType) {
            case MediaType.IMAGE_PNG_VALUE -> ".png";
            case MediaType.IMAGE_JPEG_VALUE -> ".jpg";
            default -> throw new IllegalArgumentException("Unsupported stored image media type.");
        };
    }

    private static String uuid(String value) {
        String canonical = UUID.fromString(value).toString();
        if (!canonical.equals(value)) {
            throw new IllegalArgumentException("Image path IDs must be canonical UUIDs.");
        }
        return canonical;
    }
}
