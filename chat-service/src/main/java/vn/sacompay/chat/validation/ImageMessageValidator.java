package vn.sacompay.chat.validation;

import vn.sacompay.chat.config.ChatConfiguration;
import vn.sacompay.chat.support.*;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.*;

/**
 * Validator for IMAGE type messages.
 * Validates image format, size, and dimensions.
 */
@Component
@RequiredArgsConstructor
public class ImageMessageValidator {
    private final ChatConfiguration config;
    private final MessageService messageService;

    private static final Set<String> SUPPORTED_MEDIA_TYPES = Set.of("image/png", "image/jpeg");
    private static final int MAX_DIMENSION = 4096;
    private static final long MAX_PIXELS = 16_000_000L;

    public byte[] validateAndDecode(Map<String, Object> payload) {
        validateImageEnabled();
        validateImageStructure(payload);

        Map<String, Object> img = Json.map(payload.get("image"));
        validateImageMetadata(img);

        String encoded = (String) img.get("data_base64");
        validateBase64Size(encoded);

        byte[] bytes = decodeBase64(encoded);
        validateImageBytes(bytes);
        validateImageContent(bytes, img);

        return bytes;
    }

    private void validateImageEnabled() {
        if (!config.isImageEnabled()) {
            throw new ApiException(
                    ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                    ErrorCode.IMAGE_DISABLED,
                    messageService.getMessage("error.image_disabled"),
                    false);
        }
    }

    private void validateImageStructure(Map<String, Object> payload) {
        if (payload.get("action") != null || !(payload.get("image") instanceof Map)) {
            throw ApiException.bad(messageService.getMessage("error.image_required"));
        }
    }

    private void validateImageMetadata(Map<String, Object> img) {
        if (!img.keySet().equals(Set.of("media_type", "data_base64"))
                || !SUPPORTED_MEDIA_TYPES.contains(img.get("media_type"))
                || !(img.get("data_base64") instanceof String)) {
            throw new ApiException(
                    ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                    ErrorCode.UNSUPPORTED_IMAGE,
                    messageService.getMessage("error.unsupported_image"),
                    false);
        }
    }

    private void validateBase64Size(String encoded) {
        if (encoded.length() > ((long) config.imageLimit() + 2) / 3 * 4) {
            throw new ApiException(
                    ErrorCode.PAYLOAD_TOO_LARGE,
                    ErrorCode.IMAGE_TOO_LARGE,
                    messageService.getMessage("error.image_too_large"),
                    false);
        }
    }

    private byte[] decodeBase64(String encoded) {
        try {
            return Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException e) {
            throw ApiException.bad(messageService.getMessage("error.image_base64_invalid"));
        }
    }

    private void validateImageBytes(byte[] bytes) {
        if (bytes.length == 0 || bytes.length > config.imageLimit()) {
            throw new ApiException(
                    ErrorCode.PAYLOAD_TOO_LARGE,
                    ErrorCode.IMAGE_TOO_LARGE,
                    messageService.getMessage("error.image_empty_or_large"),
                    false);
        }
    }

    private void validateImageContent(byte[] bytes, Map<String, Object> img) {
        try (ImageInputStream stream =
                new javax.imageio.stream.MemoryCacheImageInputStream(
                        new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) {
                throw ApiException.bad(messageService.getMessage("error.image_unreadable"));
            }

            ImageReader reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                validateImageDimensions(reader, img);
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw ApiException.bad(messageService.getMessage("error.image_unreadable"));
        }
    }

    private void validateImageDimensions(ImageReader reader, Map<String, Object> img) throws IOException {
        String format = reader.getFormatName();
        String media = "png".equalsIgnoreCase(format) ? "image/png"
                : "JPEG".equalsIgnoreCase(format) ? "image/jpeg" : "";

        int width = reader.getWidth(0);
        int height = reader.getHeight(0);

        if (!media.equals(img.get("media_type"))
                || width > MAX_DIMENSION
                || height > MAX_DIMENSION
                || (long) width * height > MAX_PIXELS) {
            throw ApiException.bad(messageService.getMessage("error.image_dimension_invalid"));
        }
    }
}
