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
import vn.sacompay.chat.validation.*;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.util.*;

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
    private final MessageValidator messageValidator;
    private final TextMessageValidator textMessageValidator;
    private final ActionMessageValidator actionMessageValidator;
    private final ImageMessageValidator imageMessageValidator;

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

    /**
     * Validates incoming message and returns image bytes if present.
     * Delegates to specific validators based on message type.
     */
    byte[] validate(Map<String, Object> payload) {
        // Basic validation
        messageValidator.validateBasicStructure(payload);
        messageValidator.validateClientMessageId(payload);
        String type = messageValidator.validateAndGetType(payload);
        messageValidator.validateLanguage(payload);
        messageValidator.validateText(payload);

        // Type-specific validation
        if (type.equals(MessageType.TEXT.name())) {
            textMessageValidator.validate(payload);
            return null;
        }

        if (type.equals(MessageType.ACTION.name())) {
            actionMessageValidator.validate(payload);
            return null;
        }

        // IMAGE type
        return imageMessageValidator.validateAndDecode(payload);
    }
}
