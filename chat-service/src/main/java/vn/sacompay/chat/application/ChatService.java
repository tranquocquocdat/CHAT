package vn.sacompay.chat.application;

import vn.sacompay.chat.coordination.SessionLease;
import vn.sacompay.chat.media.EncryptedImages;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.persistence.ChatRepository;
import vn.sacompay.chat.support.ApiException;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.transfer.DraftActions;
import vn.sacompay.chat.transfer.TransferProcessor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.*;
import java.io.*;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

@Service
public class ChatService {
    @Value("${chat.enabled:true}")
    boolean enabled = true;

    @Value("${chat.image-enabled:true}")
    boolean imageEnabled = true;

    final ChatRepository repository;
    final SessionLease leases;
    final TransferProcessor processor;
    final VietQrDecoder decoder;
    final EncryptedImages images;
    final Json json;
    final int maxImage;

    ChatService(
            ChatRepository repository,
            SessionLease leases,
            TransferProcessor processor,
            VietQrDecoder decoder,
            EncryptedImages images,
            Json json,
            @Value("${chat.image-limit}") int maxImage) {
        this.repository = repository;
        this.leases = leases;
        this.processor = processor;
        this.decoder = decoder;
        this.images = images;
        this.json = json;
        this.maxImage = maxImage;
    }

    public Map<String, Object> send(String chat, String owner, Map<String, Object> payload) {
        byte[] image = validate(payload);
        String hash = ChatRepository.hash(payload, json);
        String client = (String) payload.get("client_msg_id");
        Map<String, Object> replay = repository.replay(chat, owner, client, hash);
        if (replay != null) return replay;
        if (!enabled)
            throw new ApiException(
                    503,
                    "SAMI_UNAVAILABLE",
                    ChatCopy.local(
                            "Sami đang tạm ngưng phục vụ.", "Sami is temporarily unavailable."),
                    true);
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
                .containsAll(p.keySet())) throw ApiException.bad("Có trường không được hỗ trợ.");
        if (!(p.get("client_msg_id") instanceof String id) || !id.matches("[A-Za-z0-9._:-]{1,128}"))
            throw ApiException.bad("client_msg_id không hợp lệ.");
        if (!(p.get("type") instanceof String type)
                || !Set.of("TEXT", "IMAGE", "ACTION").contains(type))
            throw ApiException.bad("Loại tin nhắn không hợp lệ.");
        if (p.get("language") != null && !Set.of("vi", "en").contains(p.get("language")))
            throw ApiException.bad("Ngôn ngữ không hợp lệ.");
        if (p.get("text") != null
                && (!(p.get("text") instanceof String) || ((String) p.get("text")).length() > 500))
            throw ApiException.bad(
                    ChatCopy.local(
                            "Text tối đa 500 ký tự.", "Text must not exceed 500 characters."));
        if (type.equals("TEXT")) {
            if (!(p.get("text") instanceof String text)
                    || text.isBlank()
                    || p.get("image") != null
                    || p.get("action") != null)
                throw ApiException.bad(
                        ChatCopy.local(
                                "Tin TEXT cần nội dung text.",
                                "A TEXT message requires text content."));
            return null;
        }
        if (type.equals("ACTION")) {
            if (p.get("image") != null
                    || p.get("text") != null
                    || !(p.get("action") instanceof Map))
                throw ApiException.bad("Tin ACTION cần action.");
            Map<String, Object> a = Json.map(p.get("action"));
            if (!(a.get("draft_id") instanceof String s)
                    || s.isBlank()
                    || !(a.get("version") instanceof Integer v)
                    || v < 1) throw ApiException.bad("Action không hợp lệ.");
            if ("EDIT_DRAFT".equals(a.get("type"))) {
                if (!a.keySet().equals(Set.of("type", "draft_id", "version", "changes"))
                        || !(a.get("changes") instanceof Map))
                    throw ApiException.bad("Action không hợp lệ.");
                DraftActions.validateChanges(Json.map(a.get("changes")));
            } else if (a.get("type") != null && !"SELECT_OPTION".equals(a.get("type"))
                    || !Set.of("type", "draft_id", "version", "option_ref").containsAll(a.keySet())
                    || !(a.get("option_ref") instanceof String ref)
                    || ref.isBlank()) throw ApiException.bad("Action không hợp lệ.");
            return null;
        }
        if (!imageEnabled)
            throw new ApiException(
                    415, "IMAGE_DISABLED", "Vui lòng nhập thông tin bằng chữ.", false);
        if (p.get("action") != null || !(p.get("image") instanceof Map))
            throw ApiException.bad("Tin IMAGE cần image.");
        Map<String, Object> img = Json.map(p.get("image"));
        if (!img.keySet().equals(Set.of("media_type", "data_base64"))
                || !Set.of("image/png", "image/jpeg").contains(img.get("media_type"))
                || !(img.get("data_base64") instanceof String encoded))
            throw new ApiException(415, "UNSUPPORTED_IMAGE", "Chỉ hỗ trợ PNG hoặc JPEG.", false);
        if (encoded.length() > ((long) maxImage + 2) / 3 * 4)
            throw new ApiException(
                    413, "IMAGE_TOO_LARGE", "Ảnh vượt quá giới hạn cấu hình.", false);
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException e) {
            throw ApiException.bad("Ảnh base64 không hợp lệ.");
        }
        if (bytes.length == 0 || bytes.length > maxImage)
            throw new ApiException(413, "IMAGE_TOO_LARGE", "Ảnh rỗng hoặc quá lớn.", false);
        try (ImageInputStream stream =
                new javax.imageio.stream.MemoryCacheImageInputStream(
                        new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw ApiException.bad("Không đọc được ảnh.");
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
                        || (long) reader.getWidth(0) * reader.getHeight(0) > 16000000)
                    throw ApiException.bad("Định dạng hoặc kích thước ảnh không hợp lệ.");
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw ApiException.bad("Không đọc được ảnh.");
        }
        return bytes;
    }
}
