package vn.sacompay.chat.api;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.application.ChatService;
import vn.sacompay.chat.persistence.ChatRepository;
import vn.sacompay.chat.support.ChatProtocol;
import vn.sacompay.chat.support.ErrorCode;

import java.util.*;

@RestController
@RequestMapping(value = ChatProtocol.CHATS_PATH, produces = ChatProtocol.JSON_UTF8)
@RequiredArgsConstructor
@Slf4j
public class ChatController {
    private final ChatRepository repository;
    private final ChatService service;

    @PostMapping
    ResponseEntity<OpenChatResponse> open(HttpServletRequest request) {
        return ResponseEntity.status(ErrorCode.CREATED).body(repository.open(owner(request)));
    }

    @PostMapping(ChatProtocol.MESSAGES_PATH)
    SendResponse send(
            @PathVariable String chat,
            @RequestBody InboundMessage input,
            HttpServletRequest request) {
        var previous = org.springframework.context.i18n.LocaleContextHolder.getLocale();
        try {
            String language = input.message().language();
            if (language != null && ChatProtocol.LANGUAGES.contains(language))
                org.springframework.context.i18n.LocaleContextHolder.setLocale(
                        Locale.forLanguageTag(language));
            return service.send(chat, owner(request), input);
        } finally {
            org.springframework.context.i18n.LocaleContextHolder.setLocale(previous);
        }
    }

    @GetMapping(ChatProtocol.MESSAGES_PATH)
    HistoryPage history(
            @PathVariable String chat,
            @RequestParam(defaultValue = ChatProtocol.HISTORY_PAGE_SIZE) int limit,
            @RequestParam(required = false) String before,
            HttpServletRequest request) {
        return repository.history(chat, owner(request), limit, before);
    }

    @DeleteMapping(ChatProtocol.CHAT_PATH)
    ResponseEntity<Void> close(@PathVariable String chat, HttpServletRequest request) {
        repository.close(chat, owner(request));
        return ResponseEntity.noContent().build();
    }

    String owner(HttpServletRequest request) {
        return (String) request.getAttribute(ChatProtocol.OWNER_ATTRIBUTE);
    }
}
