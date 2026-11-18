package vn.sacompay.chat.media;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.io.TempDirFactory;
import org.junit.jupiter.api.extension.AnnotatedElementContext;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EncryptedImagesTest {
    private static final String KEY = "ZGVtby1rZXktMzItYnl0ZXMtb25seS1mb3ItdGVzdHM=";

    @TempDir(factory = WorkspaceTempDir.class)
    Path root;

    private final List<EncryptedImages> instances = new ArrayList<>();

    @AfterEach
    void closeInstances() {
        instances.forEach(EncryptedImages::close);
    }

    static final class WorkspaceTempDir implements TempDirFactory {
        @Override
        public Path createTempDirectory(AnnotatedElementContext element, ExtensionContext context)
                throws Exception {
            return Files.createTempDirectory(Path.of("target"), "encrypted-image-test-");
        }
    }

    private EncryptedImages images() {
        var images = new EncryptedImages(root.toString(), KEY);
        instances.add(images);
        return images;
    }

    @Test
    void storesCiphertextDecryptsAndDeletesAfterSuccess() {
        var images = images();
        byte[] image =
                "private-image-bytes-should-never-reach-disk".getBytes(StandardCharsets.UTF_8);
        var path = new AtomicReference<Path>();
        String result =
                images.withImage(
                        image,
                        stored -> {
                            path.set(stored);
                            assertThat(stored).exists();
                            assertThat(new String(readFile(stored), StandardCharsets.ISO_8859_1))
                                    .doesNotContain(new String(image, StandardCharsets.ISO_8859_1));
                            assertThat(images.read(stored)).isEqualTo(image);
                            return "processed";
                        });
        assertThat(result).isEqualTo("processed");
        assertThat(path.get()).doesNotExist();
    }

    @Test
    void deletesCiphertextWhenProcessingFails() {
        var images = images();
        var path = new AtomicReference<Path>();
        assertThatThrownBy(
                        () ->
                                images.withImage(
                                        new byte[] {1, 2, 3},
                                        stored -> {
                                            path.set(stored);
                                            throw new IllegalStateException("processing failed");
                                        }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("processing failed");
        assertThat(path.get()).doesNotExist();
    }

    @Test
    void usesUniqueNoncesAndRejectsTamperedCiphertext() {
        var images = images();
        byte[] bytes = new byte[] {1, 2, 3, 4};
        images.withImage(
                bytes,
                first ->
                        images.withImage(
                                bytes,
                                second -> {
                                    assertThat(readFile(first)).isNotEqualTo(readFile(second));
                                    byte[] damaged = readFile(first);
                                    damaged[damaged.length - 1] ^= 1;
                                    writeFile(first, damaged);
                                    assertThatThrownBy(() -> images.read(first))
                                            .isInstanceOf(IllegalStateException.class);
                                    return null;
                                }));
    }

    @Test
    void rejectsInvalidAesKeyInsteadOfSilentlyDerivingAnotherKey() {
        assertThatThrownBy(() -> new EncryptedImages(root.toString(), "not-base64"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new EncryptedImages(
                                        root.toString(),
                                        Base64.getEncoder().encodeToString(new byte[31])))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void newInstanceCannotDeleteOtherLiveInstancesEvenWhenFileLooksOld() {
        var first = images();
        first.withImage(
                new byte[] {1, 2, 3},
                live -> {
                    try {
                        Files.setLastModifiedTime(
                                live, FileTime.from(Instant.now().minus(3, ChronoUnit.DAYS)));
                        Files.setLastModifiedTime(
                                live.getParent(),
                                FileTime.from(Instant.now().minus(3, ChronoUnit.DAYS)));
                    } catch (Exception ex) {
                        throw new IllegalStateException(ex);
                    }
                    var second = images();
                    second.withImage(
                            new byte[] {4, 5, 6},
                            other -> {
                                assertThat(other.getParent()).isNotEqualTo(live.getParent());
                                assertThat(live).exists();
                                return null;
                            });
                    return null;
                });
    }

    @Test
    void doesNotDeleteUnrelatedFilesWhenStarting() throws Exception {
        Path unrelated = Files.write(root.resolve("keep.txt"), new byte[] {7});
        Files.setLastModifiedTime(
                unrelated, FileTime.from(Instant.now().minus(3, ChronoUnit.DAYS)));
        images();
        assertThat(unrelated).exists();
    }

    @Test
    void purgesOnlyOldCiphertextFromUnlockedPreviousInstance() throws Exception {
        Path abandoned =
                Files.createDirectory(
                        root.resolve("instance-11111111-1111-1111-1111-111111111111"));
        Files.write(abandoned.resolve(".active.lock"), new byte[0]);
        Path old = Files.write(abandoned.resolve("image-old.aes"), new byte[] {1, 2, 3});
        Path recent = Files.write(abandoned.resolve("image-recent.aes"), new byte[] {4, 5, 6});
        Path unrelated = Files.write(abandoned.resolve("keep.txt"), new byte[] {7});
        FileTime stale = FileTime.from(Instant.now().minus(3, ChronoUnit.DAYS));
        Files.setLastModifiedTime(old, stale);
        Files.setLastModifiedTime(unrelated, stale);
        Files.setLastModifiedTime(abandoned, stale);
        images();
        assertThat(old).doesNotExist();
        assertThat(recent).exists();
        assertThat(unrelated).exists();
    }

    private static byte[] readFile(Path path) {
        try {
            return Files.readAllBytes(path);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static void writeFile(Path path, byte[] bytes) {
        try {
            Files.write(path, bytes);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
