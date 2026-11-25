package vn.sacompay.chat.api;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.application.ChatService;
import vn.sacompay.chat.persistence.ChatRepository;

import java.util.*;

@RestController
@RequestMapping(value = "/sami/v1/chats", produces = "application/json;charset=UTF-8")
@RequiredArgsConstructor
@Slf4j
public class ChatController {
    private final ChatRepository repository;
    private final ChatService service;

    @PostMapping
    ResponseEntity<OpenChatResponse> open(HttpServletRequest request) {
        return ResponseEntity.status(201).body(repository.open(owner(request)));
    }

    @PostMapping("/{chat}/messages")
    SendResponse send(
            @PathVariable String chat,
            @RequestBody InboundMessage input,
            HttpServletRequest request) {
        var previous = org.springframework.context.i18n.LocaleContextHolder.getLocale();
        try {
            String language = input.message().language();
            if (language != null && Set.of("vi", "en").contains(language))
                org.springframework.context.i18n.LocaleContextHolder.setLocale(
                        Locale.forLanguageTag(language));
            return service.send(chat, owner(request), input);
        } finally {
            org.springframework.context.i18n.LocaleContextHolder.setLocale(previous);
        }
    }

    @GetMapping("/{chat}/messages")
    HistoryPage history(
            @PathVariable String chat,
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(required = false) String before,
            HttpServletRequest request) {
        return repository.history(chat, owner(request), limit, before);
    }

    @DeleteMapping("/{chat}")
    ResponseEntity<Void> close(@PathVariable String chat, HttpServletRequest request) {
        repository.close(chat, owner(request));
        return ResponseEntity.noContent().build();
    }

    String owner(HttpServletRequest request) {
        return (String) request.getAttribute("owner");
    }
}
