package io.marketplace.services.chat.client.storage;

import org.springframework.http.MediaType;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/** Local disk adapter. Paths use chat/message UUIDs, never a client-supplied filename. */
public final class LocalImageStorageClient implements ImageStorageClient {
    private final Path root;

    public LocalImageStorageClient(Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    @Override
    public StoredImage store(String chatId, String messageId, String mediaType, byte[] contents) {
        String chat = uuid(chatId);
        String message = uuid(messageId);
        String extension = extension(mediaType);
        try {
            Path storageRoot = Files.createDirectories(root).toRealPath();
            Path directory = Files.createDirectories(storageRoot.resolve(chat)).toRealPath();
            if (!directory.equals(storageRoot.resolve(chat)))
                throw new IOException("Image directory must not alias another location.");
            Path target = directory.resolve(message + extension);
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
            return new StoredImage("/sami/v1/chats/" + chat + "/messages/" + message + "/image");
        } catch (IOException error) {
            throw new UncheckedIOException("Could not store chat image.", error);
        }
    }

    @Override
    public ImageContent read(String chatId, String messageId, String mediaType) {
        String chat = uuid(chatId), message = uuid(messageId);
        try {
            Path storageRoot = root.toRealPath();
            Path directory = storageRoot.resolve(chat).toRealPath();
            Path target = directory.resolve(message + extension(mediaType)).toRealPath();
            if (!directory.equals(storageRoot.resolve(chat))
                    || !target.equals(directory.resolve(message + extension(mediaType))))
                throw new IOException("Image path must not alias another location.");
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
        if (!canonical.equals(value))
            throw new IllegalArgumentException("Image path IDs must be canonical UUIDs.");
        return canonical;
    }
}
