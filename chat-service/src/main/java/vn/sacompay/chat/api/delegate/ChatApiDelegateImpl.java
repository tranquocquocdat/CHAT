package vn.sacompay.chat.api.delegate;

import vn.sacompay.chat.security.CurrentCustomer;

import vn.sacompay.chat.generated.model.HistoryPage;
import vn.sacompay.chat.generated.model.OpenChatResponse;
import vn.sacompay.chat.generated.model.SendResponse;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import vn.sacompay.chat.api.StrictMessageBodyAdvice;
import vn.sacompay.chat.application.ChatService;
import vn.sacompay.chat.generated.api.ChatApiDelegate;
import vn.sacompay.chat.generated.model.*;
import vn.sacompay.chat.persistence.ChatRepository;
import vn.sacompay.chat.support.ChatProtocol;

/** Business implementation only; HTTP mappings and wire models are generated from api.yaml. */
@Service
@RequiredArgsConstructor
public class ChatApiDelegateImpl implements ChatApiDelegate {
    private final ChatRepository repository;
    private final ChatService service;
    private final HttpServletRequest request;

    @Override
    public ResponseEntity<OpenChatResponse> openChat() {
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .body(repository.open(customerId()));
    }

    @Override
    public ResponseEntity<SendResponse> sendMessage(String chat, MessageRequest body) {
        // Keep the raw-decoded payload: generated binding alone loses omitted-vs-null presence.
        var input = StrictMessageBodyAdvice.inbound(request);
        return ResponseEntity.ok(service.send(chat, customerId(), input));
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
