package io.marketplace.services.chat.service;

import io.marketplace.services.chat.client.storage.ImageContent;
import io.marketplace.services.chat.client.storage.ImageStorageClient;
import io.marketplace.services.chat.client.storage.StoredImage;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.common.request.InboundMessage;
import io.marketplace.services.chat.config.ChatConfiguration;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.orchestrator.ConversationOrchestrator;
import io.marketplace.services.chat.repository.ChatRepository;
import io.marketplace.services.chat.repository.ChatRepository.Started;
import io.marketplace.services.chat.service.validation.MessageValidator;
import io.marketplace.services.chat.utils.ContextUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;

import java.io.UncheckedIOException;
import java.nio.file.NoSuchFileException;
import java.util.concurrent.*;

/** Shared validation/replay, then separate TEXT and IMAGE flows. */
@Service
@Slf4j
@RequiredArgsConstructor
public class ChatService {
    private final ChatRepository repository;
    private final ConversationOrchestrator processor;
    private final ChatConfiguration config;
    private final MessageService messages;
    private final MessageValidator validator;
    private final ImageStorageClient imageStorage;
    private final ExecutorService imageStorageExecutor;

    public SendResponse send(String chat, InboundMessage incoming) {
        var customerId = ContextUtils.customerId();
        var request = incoming.message();
        byte[] image = validator.validateImage(request);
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
        return switch (request.getType()) {
            case TEXT -> sendText(chat, customerId, request, started);
            case IMAGE -> sendImage(chat, customerId, request, started, image);
        };
    }

    private SendResponse sendText(
            String chat, String customerId, MessageRequest request, Started started) {
        var result = processMessage(chat, customerId, request, started);
        return repository.finish(chat, customerId, started, result);
    }

    private SendResponse sendImage(
            String chat, String customerId, MessageRequest request, Started started, byte[] image) {
        var upload = uploadImageAsync(chat, request, image);
        var result = processMessage(chat, customerId, request, started);

        StoredImage storedImage = null;
        try {
            storedImage = upload.join();
        } catch (CompletionException error) {
            log.warn("Chat image upload failed: turn_id={}", started.turn());
            result =
                    ProcessedTurn.builder()
                            .draft(started.draft())
                            .text(messages.getMessage("ai.request_failed"))
                            .build();
        }
        return repository.finish(chat, customerId, started, result, storedImage);
    }

    private CompletableFuture<StoredImage> uploadImageAsync(
            String chat, MessageRequest request, byte[] imageBytes) {
        var image = request.getImage();
        // Only upload leaves the request thread; AI keeps locale/customer context.
        return CompletableFuture.supplyAsync(
                        () ->
                                imageStorage.store(
                                        chat,
                                        request.getClientMessageId(),
                                        image.getMediaType().getValue(),
                                        imageBytes),
                        imageStorageExecutor)
                .orTimeout(config.imageStorageTimeoutMs(), TimeUnit.MILLISECONDS);
    }

    private ProcessedTurn processMessage(
            String chat, String customerId, MessageRequest request, Started started) {
        try {
            var history = repository.aiHistory(chat, customerId, started.user());
            return processor.process(customerId, started.turn(), request, started.draft(), history);
        } catch (RuntimeException error) {
            log.warn(
                    "Chat turn failed: turn_id={}, error_type={}",
                    started.turn(),
                    error.getClass().getSimpleName());
            return ProcessedTurn.builder()
                    .draft(started.draft())
                    .text(messages.getMessage("ai.request_failed"))
                    .build();
        }
    }

    public ImageContent image(String chat, String messageId) {
        var attachment = repository.imageAttachment(chat, ContextUtils.customerId(), messageId);
        try {
            return imageStorage.read(chat, messageId, attachment.getMediaType());
        } catch (UncheckedIOException error) {
            if (error.getCause() instanceof NoSuchFileException)
                throw ApiException.missing(messages);
            throw error;
        }
    }
}
