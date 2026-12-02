package io.marketplace.services.chat.service.validation;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.ErrorCode;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.config.ChatConfiguration;
import io.marketplace.services.chat.model.api.ImageInput;
import io.marketplace.services.chat.model.api.MessageRequest;
import java.io.*;
import java.util.*;
import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

/** Business validation after strict wire decoding; image bytes never enter persisted state. */
@Component
public class MessageValidator {
    private static final String CLIENT_MESSAGE_ID_PATTERN =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final MessageService messageService;
    private final ChatConfiguration config;

    @Autowired
    public MessageValidator(MessageService messageService, ChatConfiguration config) {
        this.messageService = messageService;
        this.config = config;
    }

    public byte[] validate(MessageRequest payload) {
        validateFields(payload);
        return payload.getType() == MessageRequest.TypeEnum.IMAGE
                ? decodeImage(payload.getImage())
                : null;
    }

    /** Cheap field checks shared with the generated HTTP binding boundary. */
    public void validateFields(MessageRequest payload) {
        if (payload.getClientMessageId() == null
                || !payload.getClientMessageId().matches(CLIENT_MESSAGE_ID_PATTERN))
            bad("error.invalid_client_msg_id");
        if (payload.getType() == null) bad("error.invalid_message_type");
        if (payload.getLanguage() != null
                && !ChatProtocol.LANGUAGES.contains(payload.getLanguage()))
            bad("error.invalid_language");
        if (payload.getText() != null && payload.getText().length() > ChatProtocol.TEXT_LIMIT)
            bad("error.text_too_long");
        switch (payload.getType()) {
            case TEXT -> {
                if (payload.getText() == null
                        || payload.getText().isBlank()
                        || payload.getImage() != null) bad("error.text_required");
            }
            case IMAGE -> {
                if (payload.getImage() == null) bad("error.image_required");
                validateImageFields(payload.getImage());
            }
        }
    }

    private void validateImageFields(ImageInput image) {
        if (!config.isImageEnabled())
            throw error(
                    ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                    ErrorCode.IMAGE_DISABLED,
                    "error.image_disabled");
        if (image.getMediaType() == null
                || !Set.of(MediaType.IMAGE_PNG_VALUE, MediaType.IMAGE_JPEG_VALUE)
                        .contains(image.getMediaType().getValue())
                || image.getDataBase64() == null)
            throw error(
                    ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                    ErrorCode.UNSUPPORTED_IMAGE,
                    "error.unsupported_image");
        String encoded = image.getDataBase64();
        if (encoded.length() > ((long) config.imageLimit() + 2) / 3 * 4)
            throw error(
                    ErrorCode.PAYLOAD_TOO_LARGE,
                    ErrorCode.IMAGE_TOO_LARGE,
                    "error.image_too_large");
        if (encoded.isEmpty())
            throw error(
                    ErrorCode.PAYLOAD_TOO_LARGE,
                    ErrorCode.IMAGE_TOO_LARGE,
                    "error.image_empty_or_large");
    }

    private byte[] decodeImage(ImageInput image) {
        String encoded = image.getDataBase64();
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException e) {
            throw ApiException.bad(messageService.getMessage("error.image_base64_invalid"));
        }
        if (bytes.length == 0 || bytes.length > config.imageLimit())
            throw error(
                    ErrorCode.PAYLOAD_TOO_LARGE,
                    ErrorCode.IMAGE_TOO_LARGE,
                    "error.image_empty_or_large");
        try (ImageInputStream stream =
                new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) bad("error.image_unreadable");
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                String format = reader.getFormatName();
                String media =
                        "png".equalsIgnoreCase(format)
                                ? MediaType.IMAGE_PNG_VALUE
                                : "JPEG".equalsIgnoreCase(format) ? MediaType.IMAGE_JPEG_VALUE : "";
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (!media.equals(image.getMediaType().getValue())
                        || width > ChatProtocol.IMAGE_MAX_DIMENSION
                        || height > ChatProtocol.IMAGE_MAX_DIMENSION
                        || (long) width * height > ChatProtocol.IMAGE_MAX_PIXELS)
                    bad("error.image_dimension_invalid");
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            bad("error.image_unreadable");
        }
        return bytes;
    }

    private void bad(String key) {
        throw ApiException.bad(messageService.getMessage(key));
    }

    private ApiException error(int status, String code, String key) {
        return new ApiException(status, code, messageService.getMessage(key), false);
    }
}
