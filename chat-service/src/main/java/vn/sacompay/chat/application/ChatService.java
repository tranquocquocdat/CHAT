package vn.sacompay.chat.application;

import vn.sacompay.chat.generated.model.SendResponse;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import vn.sacompay.chat.api.request.*;
import vn.sacompay.chat.config.ChatConfiguration;
import vn.sacompay.chat.persistence.ChatRepository;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.validation.MessageValidator;

/** Validate -> replay/start -> AI/task -> save. No image decoding, storage or fallback. */
@Service
@Slf4j
public class ChatService {
    private ChatRepository repository;
    private ChatTurnProcessor processor;
    private ChatConfiguration config;
    private MessageService messages;
    private MessageValidator validator;

    @Autowired
    public ChatService(
            ChatRepository repository,
            ChatTurnProcessor processor,
            ChatConfiguration config,
            MessageService messages,
            MessageValidator validator) {
        this.repository = repository;
        this.processor = processor;
        this.config = config;
        this.messages = messages;
        this.validator = validator;
    }

    public SendResponse send(String chat, InboundMessage incoming) {
        var context = UserContext.getCurrent();
        var customerId = context.getCustomerId();
        var request = incoming.message();
        validator.validate(request);
        var replay =
                repository.replay(
                        chat, customerId, request.getClientMessageId(), incoming.payloadHash());
        if (replay != null) return replay;
        if (!config.isEnabled())
            throw new ApiException(
                    ErrorCode.SERVICE_UNAVAILABLE,
                    ErrorCode.SAMI_UNAVAILABLE,
                    messages.getBilingual("service.unavailable"),
                    true);
        var started = repository.start(chat, customerId, request, incoming.payloadHash());
        if (started.replay() != null) return started.replay();
        ProcessedTurn result;
        try {
            result = processor.process(customerId, started.turn(), request, started.draft());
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
        return repository.finish(chat, customerId, started, result);
    }
}
