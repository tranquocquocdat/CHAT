package vn.sacompay.chat.application;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.config.ChatConfiguration;
import vn.sacompay.chat.media.EncryptedImages;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.persistence.ChatRepository;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.support.ErrorCode;
import vn.sacompay.chat.support.NoticeCode;
import vn.sacompay.chat.validation.MessageValidator;

import java.util.Set;

/** One typed request, one processor outcome and two short persistence transactions. */
@Service
@RequiredArgsConstructor
public class ChatService {
    private final ChatRepository repository;
    private final ChatTurnProcessor processor;
    private final VietQrDecoder decoder;
    private final EncryptedImages images;
    private final ChatConfiguration config;
    private final MessageService messageService;
    private final MessageValidator validator;

    public SendResponse send(String chat, String owner, InboundMessage incoming) {
        MessageRequest request = incoming.message();
        byte[] image = validator.validate(request);
        SendResponse replay =
                repository.replay(chat, owner, request.clientMsgId(), incoming.payloadHash());
        if (replay != null) return replay;
        if (!config.isEnabled())
            throw new ApiException(
                    ErrorCode.SERVICE_UNAVAILABLE,
                    ErrorCode.SAMI_UNAVAILABLE,
                    messageService.getBilingual("service.unavailable"),
                    true);
        if (request.type() == MessageType.ACTION
                && request.action().effectiveType() == ActionType.EDIT_DRAFT)
            processor.validateEdit(owner, request.action().changes());
        var started = repository.start(chat, owner, request, incoming.payloadHash());
        if (started.replay() != null) return started.replay();
        ProcessedTurn result;
        try {
            result =
                    image == null
                            ? processor.process(
                                    owner, started.turn(), request, started.draft(), null)
                            : processImage(owner, started, request, image);
        } catch (RuntimeException e) {
            result = processor.failed(started.draft(), image != null);
        }
        return repository.finish(chat, owner, started, result);
    }

    private ProcessedTurn processImage(
            String owner, ChatRepository.Started started, MessageRequest request, byte[] image) {
        return images.withImage(
                image,
                path -> {
                    var qr = decoder.decode(images.read(path)).orElse(null);
                    var result =
                            processor.process(owner, started.turn(), request, started.draft(), qr);
                    return result.withImageFailure(
                            qr == null && result.blocks().stream().anyMatch(this::isImageFailure));
                });
    }

    private boolean isImageFailure(ChatBlock block) {
        String code =
                block instanceof ChatBlock.Text text
                        ? text.tbCode()
                        : block instanceof ChatBlock.Notice notice
                                ? notice.tbCode() != null ? notice.tbCode() : notice.code()
                                : null;
        return code != null
                && Set.of(
                                NoticeCode.TB_07,
                                NoticeCode.TB_10,
                                NoticeCode.TB_12,
                                NoticeCode.TB_94,
                                ErrorCode.IMAGE_UNREADABLE)
                        .contains(code);
    }
}
