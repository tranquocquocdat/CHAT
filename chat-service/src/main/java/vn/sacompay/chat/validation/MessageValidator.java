package vn.sacompay.chat.validation;

import vn.sacompay.chat.support.*;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.*;

/**
 * Validator for incoming chat messages.
 * Validates message structure, client_msg_id, type, and language.
 */
@Component
@RequiredArgsConstructor
public class MessageValidator {
    private final MessageService messageService;

    private static final Set<String> ALLOWED_FIELDS = 
            Set.of("client_msg_id", "type", "text", "language", "image", "action");
    private static final Set<String> ALLOWED_LANGUAGES = Set.of("vi", "en");

    public void validateBasicStructure(Map<String, Object> payload) {
        if (!ALLOWED_FIELDS.containsAll(payload.keySet())) {
            throw ApiException.bad(messageService.getMessage("error.unsupported_field"));
        }
    }

    public void validateClientMessageId(Map<String, Object> payload) {
        if (!(payload.get("client_msg_id") instanceof String id) 
                || !id.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw ApiException.bad(messageService.getMessage("error.invalid_client_msg_id"));
        }
    }

    public String validateAndGetType(Map<String, Object> payload) {
        if (!(payload.get("type") instanceof String type) || !MessageType.isValid(type)) {
            throw ApiException.bad(messageService.getMessage("error.invalid_message_type"));
        }
        return type;
    }

    public void validateLanguage(Map<String, Object> payload) {
        if (payload.get("language") != null 
                && !ALLOWED_LANGUAGES.contains(payload.get("language"))) {
            throw ApiException.bad(messageService.getMessage("error.invalid_language"));
        }
    }

    public void validateText(Map<String, Object> payload) {
        if (payload.get("text") != null
                && (!(payload.get("text") instanceof String) 
                    || ((String) payload.get("text")).length() > 500)) {
            throw ApiException.bad(messageService.getMessage("error.text_too_long"));
        }
    }
}
