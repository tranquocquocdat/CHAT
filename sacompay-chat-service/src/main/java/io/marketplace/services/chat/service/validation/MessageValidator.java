package io.marketplace.services.chat.service.validation;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.config.ChatConfiguration;
import io.marketplace.services.chat.model.api.ImageInput;
import io.marketplace.services.chat.model.api.MessageRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.io.*;
import java.util.*;

import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Business validation after strict wire decoding; image bytes never enter database JSON. */
@Component
@RequiredArgsConstructor
public class MessageValidator {
    private final MessageService messageService;
    private final ChatConfiguration config;

    /** Field checks run at the HTTP boundary; binary image inspection runs once in the service. */
    public byte[] validateImage(MessageRequest payload) {
        if (payload.getType() == MessageRequest.TypeEnum.IMAGE) {
            assert payload.getImage() != null;
            return inspectImage(payload.getImage());
        } else {
            return null;
        }
    }

    /** Cross-field rules only; generated model annotations enforce scalar constraints. */
    public void validateFields(MessageRequest payload) {
        switch (payload.getType()) {
            case TEXT -> {
                if (payload.getText() == null
                        || payload.getText().isBlank()
                        || payload.getImage() != null)
                    throw ApiException.bad(messageService.getMessage("error.text_required"));
            }
            case IMAGE -> {
                if (payload.getImage() == null)
                    throw ApiException.bad(messageService.getMessage("error.image_required"));
                validateImageFields(payload.getImage());
            }
        }
    }

    private void validateImageFields(ImageInput image) {
        if (!config.isImageEnabled())
            throw new ApiException(
                    ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                    ErrorCode.IMAGE_DISABLED,
                    messageService.getMessage("error.image_disabled"),
                    false);
        String encoded = image.getDataBase64();
        if (encoded.length() > ((long) config.imageLimit() + 2) / 3 * 4)
            throw new ApiException(
                    ErrorCode.PAYLOAD_TOO_LARGE,
                    ErrorCode.IMAGE_TOO_LARGE,
                    messageService.getMessage("error.image_too_large"),
                    false);
    }

    private byte[] inspectImage(ImageInput image) {
        String encoded = image.getDataBase64();
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException e) {
            throw ApiException.bad(messageService.getMessage("error.image_base64_invalid"));
        }
        if (bytes.length == 0 || bytes.length > config.imageLimit())
            throw new ApiException(
                    ErrorCode.PAYLOAD_TOO_LARGE,
                    ErrorCode.IMAGE_TOO_LARGE,
                    messageService.getMessage("error.image_empty_or_large"),
                    false);
        try (ImageInputStream stream =
                new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext())
                throw ApiException.bad(messageService.getMessage("error.image_unreadable"));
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
                    throw ApiException.bad(
                            messageService.getMessage("error.image_dimension_invalid"));
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw ApiException.bad(messageService.getMessage("error.image_unreadable"));
        }
        return bytes;
    }
}
