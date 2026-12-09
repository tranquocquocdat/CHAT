package io.marketplace.services.chat.api.delegate;

import io.marketplace.services.chat.api.ChatApiDelegate;
import io.marketplace.services.chat.api.request.InboundMessageContext;
import io.marketplace.services.chat.client.storage.ImageContent;
import io.marketplace.services.chat.model.api.HistoryPage;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.api.OpenChatResponse;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.repository.ChatRepository;
import io.marketplace.services.chat.service.ChatService;
import io.marketplace.services.chat.utils.ContextUtils;

import lombok.RequiredArgsConstructor;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ChatApiDelegateImpl implements ChatApiDelegate {
    private final ChatRepository chatRepository;
    private final ChatService chatService;
    private final InboundMessageContext inboundContext;

    @Override
    public ResponseEntity<Resource> chatMessageImage(String chatId, String messageId) {
        ImageContent image = chatService.image(chatId, messageId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(image.mediaType()))
                .body(new ByteArrayResource(image.data()));
    }

    @Override
    public ResponseEntity<OpenChatResponse> openChat() {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(chatRepository.open(ContextUtils.customerId(), ContextUtils.userName()));
    }

    @Override
    public ResponseEntity<SendResponse> sendMessage(String chatId, MessageRequest body) {

        return ResponseEntity.ok(chatService.send(chatId, inboundContext.get()));
    }

    @Override
    public ResponseEntity<HistoryPage> chatHistory(String chatId, Integer limit, String before) {
        return ResponseEntity.ok(
                chatRepository.history(chatId, ContextUtils.customerId(), limit, before));
    }

    @Override
    public ResponseEntity<Void> closeChat(String chatId) {
        chatRepository.close(chatId, ContextUtils.customerId());
        return ResponseEntity.noContent().build();
    }
}
