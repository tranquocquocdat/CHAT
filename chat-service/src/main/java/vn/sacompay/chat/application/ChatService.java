package vn.sacompay.chat.application;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.config.ChatConfiguration;
import vn.sacompay.chat.persistence.ChatRepository;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.validation.MessageValidator;

/** Validate -> replay/start -> AI/task -> save. No image decoding, storage or fallback. */
@Service
@RequiredArgsConstructor
@Slf4j
public class ChatService {
    private final ChatRepository repository;
    private final ChatTurnProcessor processor;
    private final ChatConfiguration config;
    private final MessageService messages;
    private final MessageValidator validator;

    public SendResponse send(String chat, String owner, InboundMessage incoming) {
        var request = incoming.message();
        validator.validate(request);
        var replay =
                repository.replay(chat, owner, request.clientMessageId(), incoming.payloadHash());
        if (replay != null) return replay;
        if (!config.isEnabled())
            throw new ApiException(
                    ErrorCode.SERVICE_UNAVAILABLE,
                    ErrorCode.SAMI_UNAVAILABLE,
                    messages.getBilingual("service.unavailable"),
                    true);
        if (request.type() == MessageType.ACTION)
            processor.validateEdit(owner, request.action().changes());
        var started = repository.start(chat, owner, request, incoming.payloadHash());
        if (started.replay() != null) return started.replay();
        ProcessedTurn result;
        try {
            result = processor.process(owner, started.turn(), request, started.draft());
        } catch (RuntimeException e) {
            log.warn(
                    "Chat turn failed: turn_id={}, error_type={}",
                    started.turn(),
                    e.getClass().getSimpleName());
            result =
                    new ProcessedTurn(
                            started.draft(),
                            "Chưa xử lý được yêu cầu. Bạn hãy thử lại bằng tin nhắn mới.");
        }
        return repository.finish(chat, owner, started, result);
    }
}
