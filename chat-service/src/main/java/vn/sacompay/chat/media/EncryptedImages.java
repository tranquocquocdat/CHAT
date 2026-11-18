package vn.sacompay.chat.media;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import java.util.function.Function;

@Component
public class EncryptedImages implements AutoCloseable {
    private static final byte[] MAGIC = new byte[] {'S', 'A', 'M', 'I', 'I', 'M', 'G', 1};
    private static final int NONCE_SIZE = 12;
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();
    private final Path instanceDir;
    private final FileChannel activeChannel;
    private final FileLock activeLock;

    public EncryptedImages(
            @Value("${chat.image-dir}") String dir, @Value("${chat.image-key}") String base64key) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(base64key);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Image key must be base64 AES key", ex);
        }
        if (bytes.length != 16 && bytes.length != 24 && bytes.length != 32)
            throw new IllegalArgumentException("Image key must contain 16, 24 or 32 bytes");
        key = new SecretKeySpec(bytes, "AES");
        Arrays.fill(bytes, (byte) 0);
        try {
            Path root = Path.of(dir).toAbsolutePath().normalize();
            Files.createDirectories(root);
            if (Files.isSymbolicLink(root))
                throw new IOException("Image directory cannot be a symbolic link");
            root = root.toRealPath();
            purgeStale(root);
            instanceDir = Files.createDirectory(root.resolve("instance-" + UUID.randomUUID()));
            activeChannel =
                    FileChannel.open(
                            instanceDir.resolve(".active.lock"),
                            StandardOpenOption.CREATE_NEW,
                            StandardOpenOption.WRITE);
            activeLock = activeChannel.lock();
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot initialize encrypted image storage", ex);
        }
    }

    public <T> T withImage(byte[] bytes, Function<Path, T> work) {
        Path stored = null;
        try {
            byte[] nonce = new byte[NONCE_SIZE];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(MAGIC);
            byte[] encrypted = cipher.doFinal(bytes);
            byte[] record =
                    ByteBuffer.allocate(MAGIC.length + NONCE_SIZE + encrypted.length)
                            .put(MAGIC)
                            .put(nonce)
                            .put(encrypted)
                            .array();
            stored = Files.createTempFile(instanceDir, "image-", ".aes");
            // Only ciphertext reaches the filesystem; image decoding uses read() in memory.
            Files.write(stored, record, StandardOpenOption.TRUNCATE_EXISTING);
            return work.apply(stored);
        } catch (GeneralSecurityException | IOException ex) {
            throw new IllegalStateException("Cannot process encrypted image", ex);
        } finally {
            if (stored != null) {
                try {
                    Files.deleteIfExists(stored);
                } catch (IOException ex) {
                    throw new IllegalStateException("Cannot delete temporary encrypted image", ex);
                }
            }
        }
    }

    public byte[] read(Path path) {
        try {
            Path candidate = path.toAbsolutePath().normalize();
            if (!instanceDir.equals(candidate.getParent())
                    || !Files.isRegularFile(candidate, LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Image path outside this instance");
            byte[] record = Files.readAllBytes(candidate);
            if (record.length < MAGIC.length + NONCE_SIZE + 16
                    || !Arrays.equals(MAGIC, Arrays.copyOf(record, MAGIC.length)))
                throw new IOException("Invalid encrypted image record");
            byte[] nonce = Arrays.copyOfRange(record, MAGIC.length, MAGIC.length + NONCE_SIZE);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(MAGIC);
            return cipher.doFinal(
                    record, MAGIC.length + NONCE_SIZE, record.length - MAGIC.length - NONCE_SIZE);
        } catch (GeneralSecurityException | IOException ex) {
            throw new IllegalStateException("Cannot read encrypted image", ex);
        }
    }

    private static void purgeStale(Path root) throws IOException {
        Instant cutoff = Instant.now().minus(24, ChronoUnit.HOURS);
        try (DirectoryStream<Path> directories = Files.newDirectoryStream(root, "instance-*")) {
            for (Path directory : directories) {
                if (!directory.getFileName().toString().matches("instance-[a-f0-9-]{36}")
                        || !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)
                        || !Files.getLastModifiedTime(directory, LinkOption.NOFOLLOW_LINKS)
                                .toInstant()
                                .isBefore(cutoff)) continue;
                Path marker = directory.resolve(".active.lock");
                if (!Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS)) continue;
                // A live process retains this OS lock even if timestamps are old. Never follow
                // links.
                try (var channel =
                        FileChannel.open(
                                marker, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
                    try (var lock = channel.tryLock()) {
                        if (lock == null) continue;
                        try (DirectoryStream<Path> files =
                                Files.newDirectoryStream(directory, "image-*.aes")) {
                            for (Path file : files) {
                                if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                                        && Files.getLastModifiedTime(
                                                        file, LinkOption.NOFOLLOW_LINKS)
                                                .toInstant()
                                                .isBefore(cutoff)) Files.deleteIfExists(file);
                            }
                        }
                    }
                } catch (OverlappingFileLockException | IOException ignored) {
                    // Another live instance or inaccessible storage is left untouched.
                }
            }
        }
    }

    @Override
    @PreDestroy
    public void close() {
        try {
            activeLock.release();
            activeChannel.close();
            Files.deleteIfExists(instanceDir.resolve(".active.lock"));
            Files.deleteIfExists(instanceDir);
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot close encrypted image storage", ex);
        }
    }
}
