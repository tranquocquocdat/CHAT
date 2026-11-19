package vn.sacompay.chat.application;

import vn.sacompay.chat.config.ChatConfiguration;
import vn.sacompay.chat.coordination.SessionLease;
import vn.sacompay.chat.media.EncryptedImages;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.persistence.ChatRepository;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.transfer.DraftActions;
import vn.sacompay.chat.transfer.TransferProcessor;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.util.*;
import java.io.*;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatService {
    private final ChatRepository repository;
    private final SessionLease leases;
    private final TransferProcessor processor;
    private final VietQrDecoder decoder;
    private final EncryptedImages images;
    private final Json json;
    private final ChatConfiguration config;
    private final MessageService messageService;

    public Map<String, Object> send(String chat, String owner, Map<String, Object> payload) {
        byte[] image = validate(payload);
        String hash = ChatRepository.hash(payload, json);
        String client = (String) payload.get("client_msg_id");
        Map<String, Object> replay = repository.replay(chat, owner, client, hash);
        if (replay != null) return replay;
        
        if (!config.isEnabled()) {
            throw new ApiException(
                    ErrorCode.SERVICE_UNAVAILABLE,
                    ErrorCode.SAMI_UNAVAILABLE,
                    messageService.getBilingual("service.unavailable"),
                    true);
        }
        if ("ACTION".equals(payload.get("type"))
                && "EDIT_DRAFT".equals(Json.map(payload.get("action")).get("type")))
            processor.validateEdit(owner, Json.map(Json.map(payload.get("action")).get("changes")));
        String lease = leases.acquire(chat);
        try {
            ChatRepository.Started start = repository.start(chat, owner, payload, hash);
            if (start.replay() != null) return start.replay();
            TransferProcessor.Result result;
            try {
                if (image != null)
                    result =
                            images.withImage(
                                    image,
                                    path -> {
                                        VietQrDecoder.Decoded qr =
                                                decoder.decode(images.read(path)).orElse(null);
                                        var processed =
                                                processor.process(
                                                        owner,
                                                        start.turn(),
                                                        payload,
                                                        start.draft(),
                                                        qr);
                                        boolean failed =
                                                qr == null
                                                        && processed.blocks().stream()
                                                                .anyMatch(
                                                                        b ->
                                                                                Set.of(
                                                                                                "TB-07",
                                                                                                "TB-10",
                                                                                                "TB-12",
                                                                                                "TB-94",
                                                                                                "IMAGE_UNREADABLE")
                                                                                        .contains(
                                                                                                Objects
                                                                                                        .toString(
                                                                                                                b
                                                                                                                        .getOrDefault(
                                                                                                                                "tb_code",
                                                                                                                                b
                                                                                                                                        .get(
                                                                                                                                                "code")),
                                                                                                                "")));
                                        return new TransferProcessor.Result(
                                                processed.draft(),
                                                processed.phase(),
                                                processed.blocks(),
                                                processed.closeDraft(),
                                                failed);
                                    });
                else result = processor.process(owner, start.turn(), payload, start.draft(), null);
            } catch (RuntimeException e) {
                var error =
                        processor.render(
                                start.draft(),
                                new ArrayList<>(
                                        List.of(
                                                TransferProcessor.notice(
                                                        "PROCESSING_ERROR",
                                                        "Không thể xử lý lượt này. Các dữ liệu đã lưu được giữ lại; hãy gửi tin mới."))));
                result =
                        new TransferProcessor.Result(
                                error.draft(), error.phase(), error.blocks(), false, image != null);
            }
            return repository.finish(chat, owner, start, result);
        } finally {
            leases.release(chat, lease);
        }
    }

    byte[] validate(Map<String, Object> p) {
        if (!Set.of("client_msg_id", "type", "text", "language", "image", "action")
                .containsAll(p.keySet())) {
            throw ApiException.bad(messageService.getMessage("error.unsupported_field"));
        }
        if (!(p.get("client_msg_id") instanceof String id) || !id.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw ApiException.bad(messageService.getMessage("error.invalid_client_msg_id"));
        }
        if (!(p.get("type") instanceof String type) || !MessageType.isValid(type)) {
            throw ApiException.bad(messageService.getMessage("error.invalid_message_type"));
        }
        if (p.get("language") != null && !Set.of("vi", "en").contains(p.get("language"))) {
            throw ApiException.bad(messageService.getMessage("error.invalid_language"));
        }
        if (p.get("text") != null
                && (!(p.get("text") instanceof String) || ((String) p.get("text")).length() > 500)) {
            throw ApiException.bad(messageService.getMessage("error.text_too_long"));
        }
        if (type.equals(MessageType.TEXT.name())) {
            if (!(p.get("text") instanceof String text)
                    || text.isBlank()
                    || p.get("image") != null
                    || p.get("action") != null) {
                throw ApiException.bad(messageService.getMessage("error.text_required"));
            }
            return null;
        }
        if (type.equals(MessageType.ACTION.name())) {
            if (p.get("image") != null
                    || p.get("text") != null
                    || !(p.get("action") instanceof Map)) {
                throw ApiException.bad(messageService.getMessage("error.action_required"));
            }
            Map<String, Object> a = Json.map(p.get("action"));
            if (!(a.get("draft_id") instanceof String s)
                    || s.isBlank()
                    || !(a.get("version") instanceof Integer v)
                    || v < 1) {
                throw ApiException.bad(messageService.getMessage("error.invalid_action"));
            }
            if ("EDIT_DRAFT".equals(a.get("type"))) {
                if (!a.keySet().equals(Set.of("type", "draft_id", "version", "changes"))
                        || !(a.get("changes") instanceof Map)) {
                    throw ApiException.bad(messageService.getMessage("error.invalid_action"));
                }
                DraftActions.validateChanges(Json.map(a.get("changes")));
            } else if (a.get("type") != null && !"SELECT_OPTION".equals(a.get("type"))
                    || !Set.of("type", "draft_id", "version", "option_ref").containsAll(a.keySet())
                    || !(a.get("option_ref") instanceof String ref)
                    || ref.isBlank()) {
                throw ApiException.bad(messageService.getMessage("error.invalid_action"));
            }
            return null;
        }
        if (!config.isImageEnabled()) {
            throw new ApiException(
                    ErrorCode.UNSUPPORTED_MEDIA_TYPE, 
                    ErrorCode.IMAGE_DISABLED, 
                    messageService.getMessage("error.image_disabled"), 
                    false);
        }
        if (p.get("action") != null || !(p.get("image") instanceof Map)) {
            throw ApiException.bad(messageService.getMessage("error.image_required"));
        }
        Map<String, Object> img = Json.map(p.get("image"));
        if (!img.keySet().equals(Set.of("media_type", "data_base64"))
                || !Set.of("image/png", "image/jpeg").contains(img.get("media_type"))
                || !(img.get("data_base64") instanceof String encoded)) {
            throw new ApiException(
                    ErrorCode.UNSUPPORTED_MEDIA_TYPE, 
                    ErrorCode.UNSUPPORTED_IMAGE, 
                    messageService.getMessage("error.unsupported_image"), 
                    false);
        }
        if (encoded.length() > ((long) config.imageLimit() + 2) / 3 * 4) {
            throw new ApiException(
                    ErrorCode.PAYLOAD_TOO_LARGE, 
                    ErrorCode.IMAGE_TOO_LARGE, 
                    messageService.getMessage("error.image_too_large"), 
                    false);
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException e) {
            throw ApiException.bad(messageService.getMessage("error.image_base64_invalid"));
        }
        if (bytes.length == 0 || bytes.length > config.imageLimit()) {
            throw new ApiException(
                    ErrorCode.PAYLOAD_TOO_LARGE, 
                    ErrorCode.IMAGE_TOO_LARGE, 
                    messageService.getMessage("error.image_empty_or_large"), 
                    false);
        }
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
                String format = reader.getFormatName();
                String media =
                        "png".equalsIgnoreCase(format)
                                ? "image/png"
                                : "JPEG".equalsIgnoreCase(format) ? "image/jpeg" : "";
                if (!media.equals(img.get("media_type"))
                        || reader.getWidth(0) > 4096
                        || reader.getHeight(0) > 4096
                        || (long) reader.getWidth(0) * reader.getHeight(0) > 16000000) {
                    throw ApiException.bad(messageService.getMessage("error.image_dimension_invalid"));
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw ApiException.bad(messageService.getMessage("error.image_unreadable"));
        }
        return bytes;
    }
}
