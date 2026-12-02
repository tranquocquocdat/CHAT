package io.marketplace.services.chat.service;

import io.marketplace.services.chat.common.constant.ErrorCode;
import io.marketplace.services.chat.common.context.UserContext;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.common.request.InboundMessage;
import io.marketplace.services.chat.config.ChatConfiguration;
import io.marketplace.services.chat.model.ProcessedTurn;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.repository.ChatRepository;
import io.marketplace.services.chat.service.validation.MessageValidator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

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
            result = new ProcessedTurn(started.draft(), messages.getMessage("ai.request_failed"));
        }
        return repository.finish(chat, customerId, started, result);
    }
}
