package vn.sacompay.chat.validation;

import vn.sacompay.chat.support.*;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.Map;

/**
 * Validator for TEXT type messages.
 */
@Component
@RequiredArgsConstructor
public class TextMessageValidator {
    private final MessageService messageService;

    public void validate(Map<String, Object> payload) {
        if (!(payload.get("text") instanceof String text)
                || text.isBlank()
                || payload.get("image") != null
                || payload.get("action") != null) {
            throw ApiException.bad(messageService.getMessage("error.text_required"));
        }
    }
}
