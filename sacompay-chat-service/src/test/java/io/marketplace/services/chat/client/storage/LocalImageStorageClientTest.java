package io.marketplace.services.chat.client.storage;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.stream.Stream;

class LocalImageStorageClientTest {
    @TempDir Path root;

    @ParameterizedTest
    @CsvSource({"image/png,png", "image/jpeg,jpg"})
    void storesOriginalBytesWithoutLeavingTemporaryFiles(String mediaType, String extension)
            throws Exception {
        String chat = UUID.randomUUID().toString();
        String message = UUID.randomUUID().toString();
        byte[] original = {0, 1, 2, 3, 4, -1};
        LocalImageStorageClient storage = new LocalImageStorageClient(root);

        storage.store(chat, message, mediaType, original);

        assertThat(root.resolve(chat).resolve(message + "." + extension))
                .hasBinaryContent(original);
        assertThat(storage.read(chat, message, mediaType).data()).containsExactly(original);
        assertThat(storage.read(chat, message, mediaType).mediaType()).isEqualTo(mediaType);
        try (Stream<Path> files = Files.list(root.resolve(chat))) {
            assertThat(files.map(path -> path.getFileName().toString()).toList())
                    .containsExactly(message + "." + extension);
        }
    }

    @Test
    void sameClientMessageIdInTwoChatsDoesNotOverwriteOtherImages() {
        LocalImageStorageClient storage = new LocalImageStorageClient(root);
        String firstChat = UUID.randomUUID().toString();
        String secondChat = UUID.randomUUID().toString();
        String message = UUID.randomUUID().toString();

        storage.store(firstChat, message, "image/png", new byte[] {1});
        storage.store(secondChat, message, "image/png", new byte[] {2});

        assertThat(root.resolve(firstChat).resolve(message + ".png"))
                .hasBinaryContent(new byte[] {1});
        assertThat(root.resolve(secondChat).resolve(message + ".png"))
                .hasBinaryContent(new byte[] {2});
    }

    @Test
    void aDirectoryAliasCannotOverwriteAnotherChatsImage() throws Exception {
        LocalImageStorageClient storage = new LocalImageStorageClient(root);
        String firstChat = UUID.randomUUID().toString();
        String secondChat = UUID.randomUUID().toString();
        String message = UUID.randomUUID().toString();
        storage.store(firstChat, message, "image/png", new byte[] {1});
        Path alias = root.resolve(secondChat);
        Path target = root.resolve(firstChat);
        if (System.getProperty("os.name").startsWith("Windows")) {
            Process command =
                    new ProcessBuilder(
                                    "cmd.exe",
                                    "/d",
                                    "/c",
                                    "mklink",
                                    "/J",
                                    alias.toString(),
                                    target.toString())
                            .redirectErrorStream(true)
                            .start();
            String output = new String(command.getInputStream().readAllBytes());
            assertThat(command.waitFor()).as(output).isZero();
        } else {
            Files.createSymbolicLink(alias, target);
        }
        try {
            assertThatExceptionOfType(UncheckedIOException.class)
                    .isThrownBy(
                            () -> storage.store(secondChat, message, "image/png", new byte[] {2}));
            assertThat(target.resolve(message + ".png")).hasBinaryContent(new byte[] {1});
        } finally {
            Files.deleteIfExists(alias);
        }
    }

    @Test
    void repeatedWriteUsesTheSameFile() throws Exception {
        LocalImageStorageClient storage = new LocalImageStorageClient(root);
        String chat = UUID.randomUUID().toString();
        String message = UUID.randomUUID().toString();

        storage.store(chat, message, "image/png", new byte[] {1, 2});
        storage.store(chat, message, "image/png", new byte[] {1, 2});

        assertThat(root.resolve(chat).resolve(message + ".png"))
                .hasBinaryContent(new byte[] {1, 2});
        try (Stream<Path> files = Files.list(root.resolve(chat))) {
            assertThat(files.count()).isEqualTo(1);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"../outside", "C:/outside", "1-1-1-1-1"})
    void rejectsPathComponentsThatAreNotCanonicalUuids(String invalid) throws Exception {
        LocalImageStorageClient storage = new LocalImageStorageClient(root);
        String valid = UUID.randomUUID().toString();

        assertThatIllegalArgumentException()
                .isThrownBy(() -> storage.store(invalid, valid, "image/png", new byte[] {1}));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> storage.store(valid, invalid, "image/png", new byte[] {1}));
        try (Stream<Path> files = Files.list(root)) {
            assertThat(files.count()).isZero();
        }
    }

    @Test
    void storageErrorsDoNotReportSuccessOrOverwriteAnUnrelatedFile() throws Exception {
        String chat = UUID.randomUUID().toString();
        Files.writeString(root.resolve(chat), "blocked");
        LocalImageStorageClient storage = new LocalImageStorageClient(root);

        assertThatExceptionOfType(UncheckedIOException.class)
                .isThrownBy(
                        () ->
                                storage.store(
                                        chat,
                                        UUID.randomUUID().toString(),
                                        "image/png",
                                        new byte[] {1}));

        assertThat(root.resolve(chat)).hasContent("blocked");
    }
}
