package vn.sacompay.chat.api.delegate;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import vn.sacompay.chat.api.StrictMessageBodyAdvice;
import vn.sacompay.chat.api.mapper.ApiResponseMapper;
import vn.sacompay.chat.application.ChatService;
import vn.sacompay.chat.generated.api.ChatApiDelegate;
import vn.sacompay.chat.generated.model.*;
import vn.sacompay.chat.persistence.ChatRepository;
import vn.sacompay.chat.support.ChatProtocol;
import java.util.Locale;

/** Business implementation only; HTTP mappings and wire models are generated from api.yaml. */
@Service
@RequiredArgsConstructor
public class ChatApiDelegateImpl implements ChatApiDelegate {
    private final ChatRepository repository;
    private final ChatService service;
    private final ApiResponseMapper mapper;
    private final HttpServletRequest request;

    @Override
    public ResponseEntity<OpenChatResponse> openChat() {
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .body(mapper.open(repository.open(owner())));
    }

    @Override
    public ResponseEntity<SendResponse> sendMessage(String chat, MessageRequest body) {
        // Keep the raw-decoded payload: generated binding alone loses omitted-vs-null presence.
        var input = StrictMessageBodyAdvice.inbound(request);
        var previous = LocaleContextHolder.getLocale();
        try {
            String language = input.message().language();
            if (language != null && ChatProtocol.LANGUAGES.contains(language))
                LocaleContextHolder.setLocale(Locale.forLanguageTag(language));
            return ResponseEntity.ok(mapper.send(service.send(chat, owner(), input)));
        } finally {
            LocaleContextHolder.setLocale(previous);
        }
    }

    @Override
    public ResponseEntity<HistoryPage> chatHistory(String chat, Integer limit, String before) {
        return ResponseEntity.ok(mapper.history(repository.history(chat, owner(), limit, before)));
    }

    @Override
    public ResponseEntity<Void> closeChat(String chat) {
        repository.close(chat, owner());
        return ResponseEntity.noContent().build();
    }

    private String owner() {
        return (String) request.getAttribute(ChatProtocol.OWNER_ATTRIBUTE);
    }
}
