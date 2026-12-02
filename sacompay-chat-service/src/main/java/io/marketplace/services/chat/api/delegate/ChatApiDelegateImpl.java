package io.marketplace.services.chat.api.delegate;

import io.marketplace.services.chat.api.ChatApiDelegate;
import io.marketplace.services.chat.common.security.CurrentCustomer;
import io.marketplace.services.chat.controller.advice.StrictMessageBodyAdvice;
import io.marketplace.services.chat.model.api.HistoryPage;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.api.OpenChatResponse;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.repository.ChatRepository;
import io.marketplace.services.chat.service.ChatService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

/** Business implementation only; HTTP mappings and wire models are generated from api.yaml. */
@Service
@RequiredArgsConstructor
public class ChatApiDelegateImpl implements ChatApiDelegate {
    private final ChatRepository repository;
    private final ChatService service;
    private final HttpServletRequest request;

    @Override
    public ResponseEntity<OpenChatResponse> openChat() {
        return ResponseEntity.status(HttpStatus.CREATED).body(repository.open(customerId()));
    }

    @Override
    public ResponseEntity<SendResponse> sendMessage(String chat, MessageRequest body) {
        // Keep the raw-decoded payload: generated binding alone loses omitted-vs-null presence.
        var input = StrictMessageBodyAdvice.inbound(request);
        return ResponseEntity.ok(service.send(chat, input));
    }

    @Override
    public ResponseEntity<HistoryPage> chatHistory(String chat, Integer limit, String before) {
        return ResponseEntity.ok(repository.history(chat, customerId(), limit, before));
    }

    @Override
    public ResponseEntity<Void> closeChat(String chat) {
        repository.close(chat, customerId());
        return ResponseEntity.noContent().build();
    }

    private String customerId() {
        return CurrentCustomer.customerId(request);
    }
}
