package vn.sacompay.chat.api;

import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.application.ChatService;
import vn.sacompay.chat.persistence.ChatRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping(value = "/sami/v1/chats", produces = "application/json;charset=UTF-8")
@RequiredArgsConstructor
@Slf4j
public class ChatController {
    private final ChatRepository repository;
    private final ChatService service;
    private final DtoConverter dtoConverter;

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

    /**
     * Type-safe DTO endpoint for sending messages.
     * New endpoint path: /sami/v1/chats/{chat}/messages/v2
     */
    @PostMapping("/{chat}/messages/v2")
    TurnCompleteResponse sendWithDto(
            @PathVariable String chat,
            @Valid @RequestBody SendMessageRequest request,
            HttpServletRequest httpRequest) {
        var previous = org.springframework.context.i18n.LocaleContextHolder.getLocale();
        try {
            // Set locale from request
            if (request.language() != null && Set.of("vi", "en").contains(request.language())) {
                org.springframework.context.i18n.LocaleContextHolder.setLocale(
                        Locale.forLanguageTag(request.language()));
            }
            
            // Convert DTO to Map for internal processing
            Map<String, Object> input = dtoConverter.toMap(request);
            
            // Process message
            Map<String, Object> response = service.send(chat, owner(httpRequest), input);
            
            // Convert Map response to DTO
            return dtoConverter.toTurnCompleteResponse(response);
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

    /**
     * Type-safe DTO endpoint for message history.
     * New endpoint path: /sami/v1/chats/{chat}/messages/v2
     */
    @GetMapping("/{chat}/messages/v2")
    HistoryResponse historyWithDto(
            @PathVariable String chat,
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(required = false) String before,
            HttpServletRequest request) {
        Map<String, Object> response = repository.history(chat, owner(request), limit, before);
        
        // Convert to DTO
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) response.get("items");
        List<MessageDto> messages = items != null 
            ? items.stream().map(dtoConverter::toMessageDto).toList()
            : List.of();
        
        return new HistoryResponse(
            messages,
            (String) response.get("next_cursor"),
            Boolean.TRUE.equals(response.get("has_more"))
        );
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
