package vn.sacompay.chat.api;

import vn.sacompay.chat.application.ChatService;
import vn.sacompay.chat.persistence.ChatRepository;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping(value = "/sami/v1/chats", produces = "application/json;charset=UTF-8")
public class ChatController {
    final ChatRepository repository;
    final ChatService service;

    ChatController(ChatRepository repository, ChatService service) {
        this.repository = repository;
        this.service = service;
    }

    @PostMapping
    ResponseEntity<Map<String, Object>> open(HttpServletRequest request) {
        return ResponseEntity.status(201).body(repository.open(owner(request)));
    }

    @PostMapping("/{chat}/messages")
    Map<String, Object> send(
            @PathVariable String chat,
            @RequestBody Map<String, Object> input,
            HttpServletRequest request) {
        var previous = org.springframework.context.i18n.LocaleContextHolder.getLocale();
        try {
            if (input.get("language") instanceof String language
                    && Set.of("vi", "en").contains(language))
                org.springframework.context.i18n.LocaleContextHolder.setLocale(
                        Locale.forLanguageTag(language));
            return service.send(chat, owner(request), input);
        } finally {
            org.springframework.context.i18n.LocaleContextHolder.setLocale(previous);
        }
    }

    @GetMapping("/{chat}/messages")
    Map<String, Object> history(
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
