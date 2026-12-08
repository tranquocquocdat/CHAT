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
import io.marketplace.services.chat.repository.ChatTurnRepository;
import io.marketplace.services.chat.repository.ChatTurnRepository.StartedTurn;
import io.marketplace.services.chat.service.validation.MessageValidator;
import io.marketplace.services.chat.utils.ContextUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;

import java.io.UncheckedIOException;
import java.nio.file.NoSuchFileException;
import java.util.concurrent.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class ChatService {
    private final ChatRepository chatRepository;
    private final ChatTurnRepository chatTurnRepository;
    private final ConversationHistoryService conversationHistoryService;
    private final ConversationOrchestrator conversationOrchestrator;
    private final ChatConfiguration chatConfiguration;
    private final MessageService messageService;
    private final MessageValidator messageValidator;
    private final ImageStorageClient imageStorageClient;
    private final ExecutorService imageStorageExecutor;

    public SendResponse send(String chatId, InboundMessage incoming) {
        var customerId = ContextUtils.customerId();
        var request = incoming.message();
        byte[] image = messageValidator.validateImage(request);
        var replay =
                chatTurnRepository.replay(
                        chatId, customerId, request.getClientMessageId(), incoming.payloadHash());
        if (replay != null) {
            return replay;
        }
        if (!chatConfiguration.isEnabled()) {
            throw new ApiException(
                    ErrorCode.SERVICE_UNAVAILABLE,
                    ErrorCode.SAMI_UNAVAILABLE,
                    messageService.getBilingual("service.unavailable"),
                    true);
        }
        var started = chatTurnRepository.start(chatId, customerId, request, incoming.payloadHash());
        if (started.replay() != null) {
            return started.replay();
        }
        return switch (request.getType()) {
            case TEXT -> sendText(chatId, customerId, request, started);
            case IMAGE -> sendImage(chatId, customerId, request, started, image);
        };
    }

    private SendResponse sendText(
            String chatId, String customerId, MessageRequest request, StartedTurn started) {
        var result = processMessage(chatId, customerId, request, started);
        return chatTurnRepository.finish(chatId, customerId, started, result);
    }

    private SendResponse sendImage(
            String chatId,
            String customerId,
            MessageRequest request,
            StartedTurn started,
            byte[] image) {
        var upload = uploadImageAsync(chatId, request, image);
        var result = processMessage(chatId, customerId, request, started);

        StoredImage storedImage = null;
        try {
            storedImage = upload.join();
        } catch (CompletionException error) {
            log.warn("Chat image upload failed: turn_id={}", started.turnId());
            result =
                    ProcessedTurn.builder()
                            .draft(started.draft())
                            .text(messageService.getMessage("ai.request_failed"))
                            .build();
        }
        return chatTurnRepository.finish(chatId, customerId, started, result, storedImage);
    }

    private CompletableFuture<StoredImage> uploadImageAsync(
            String chatId, MessageRequest request, byte[] imageBytes) {
        var image = request.getImage();

        return CompletableFuture.supplyAsync(
                        () ->
                                imageStorageClient.store(
                                        chatId,
                                        request.getClientMessageId(),
                                        image.getMediaType().getValue(),
                                        imageBytes),
                        imageStorageExecutor)
                .orTimeout(chatConfiguration.imageStorageTimeoutMs(), TimeUnit.MILLISECONDS);
    }

    private ProcessedTurn processMessage(
            String chatId, String customerId, MessageRequest request, StartedTurn started) {
        try {
            var history = conversationHistoryService.load(chatId, customerId, started.user());
            return conversationOrchestrator.process(
                    customerId, started.turnId(), request, started.draft(), history);
        } catch (RuntimeException error) {
            log.warn(
                    "Chat turn failed: turn_id={}, error_type={}",
                    started.turnId(),
                    error.getClass().getSimpleName());
            return ProcessedTurn.builder()
                    .draft(started.draft())
                    .text(messageService.getMessage("ai.request_failed"))
                    .build();
        }
    }

    public ImageContent image(String chatId, String messageId) {
        var attachment =
                chatRepository.imageAttachment(chatId, ContextUtils.customerId(), messageId);
        try {
            return imageStorageClient.read(chatId, messageId, attachment.getMediaType());
        } catch (UncheckedIOException error) {
            if (error.getCause() instanceof NoSuchFileException) {
                throw ApiException.missing(messageService);
            }
            throw error;
        }
    }
}
