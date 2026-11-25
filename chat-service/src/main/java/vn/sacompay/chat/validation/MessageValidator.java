package vn.sacompay.chat.validation;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.config.ChatConfiguration;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.transfer.DraftActions;

import java.io.*;
import java.util.*;

import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;

/** Business validation after strict wire decoding; image bytes never enter persisted state. */
@Component
@RequiredArgsConstructor
public class MessageValidator {
    private final MessageService messageService;
    private final ChatConfiguration config;

    public byte[] validate(MessageRequest payload) {
        if (payload.clientMsgId() == null
                || !payload.clientMsgId().matches("[A-Za-z0-9._:-]{1,128}"))
            bad("error.invalid_client_msg_id");
        if (payload.type() == null) bad("error.invalid_message_type");
        if (payload.language() != null && !Set.of("vi", "en").contains(payload.language()))
            bad("error.invalid_language");
        if (payload.text() != null && payload.text().length() > 500) bad("error.text_too_long");
        return switch (payload.type()) {
            case TEXT -> {
                if (payload.text() == null
                        || payload.text().isBlank()
                        || payload.image() != null
                        || payload.action() != null) bad("error.text_required");
                yield null;
            }
            case ACTION -> {
                if (payload.image() != null || payload.text() != null || payload.action() == null)
                    bad("error.action_required");
                ActionInput action = payload.action();
                if (action.draftId() == null
                        || action.draftId().isBlank()
                        || action.version() == null
                        || action.version() < 1) bad("error.invalid_action");
                if (action.effectiveType() == ActionType.EDIT_DRAFT) {
                    if (action.changes() == null || action.optionRef() != null)
                        bad("error.invalid_action");
                    DraftActions.validateChanges(action.changes());
                } else if (action.optionRef() == null
                        || action.optionRef().isBlank()
                        || action.changes() != null) bad("error.invalid_action");
                yield null;
            }
            case IMAGE -> {
                if (payload.action() != null || payload.image() == null)
                    bad("error.image_required");
                yield decodeImage(payload.image());
            }
        };
    }

    private byte[] decodeImage(ImageInput image) {
        if (!config.isImageEnabled())
            throw error(415, ErrorCode.IMAGE_DISABLED, "error.image_disabled");
        if (image.mediaType() == null
                || !Set.of("image/png", "image/jpeg").contains(image.mediaType())
                || image.dataBase64() == null)
            throw error(415, ErrorCode.UNSUPPORTED_IMAGE, "error.unsupported_image");
        String encoded = image.dataBase64();
        if (encoded.length() > ((long) config.imageLimit() + 2) / 3 * 4)
            throw error(413, ErrorCode.IMAGE_TOO_LARGE, "error.image_too_large");
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException e) {
            throw ApiException.bad(messageService.getMessage("error.image_base64_invalid"));
        }
        if (bytes.length == 0 || bytes.length > config.imageLimit())
            throw error(413, ErrorCode.IMAGE_TOO_LARGE, "error.image_empty_or_large");
        try (ImageInputStream stream =
                new javax.imageio.stream.MemoryCacheImageInputStream(
                        new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) bad("error.image_unreadable");
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                String format = reader.getFormatName();
                String media =
                        "png".equalsIgnoreCase(format)
                                ? "image/png"
                                : "JPEG".equalsIgnoreCase(format) ? "image/jpeg" : "";
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (!media.equals(image.mediaType())
                        || width > 4096
                        || height > 4096
                        || (long) width * height > 16_000_000L)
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
