package io.marketplace.services.chat.common.i18n;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;

/**
 * Service for internationalized message retrieval. Provides methods to get messages in the current
 * locale or specific locale.
 */
@Service
@RequiredArgsConstructor
public class MessageService {
    private final MessageSource messageSource;

    /** Get message in current locale. */
    public String getMessage(String code, Object... args) {
        return messageSource.getMessage(code, args, LocaleContextHolder.getLocale());
    }

    /** Get message with fallback. */
    public String getMessage(String code, String defaultMessage, Object... args) {
        return messageSource.getMessage(
                code, args, defaultMessage, LocaleContextHolder.getLocale());
    }

    /** Get message for both Vietnamese and English. */
    public String getBilingual(String code, Object... args) {
        String vi =
                messageSource.getMessage(
                        code, args, Locale.forLanguageTag(ChatProtocol.LANGUAGE_VI));
        String en = messageSource.getMessage(code, args, Locale.ENGLISH);
        return vi.equals(en) ? vi : vi + " " + en;
    }
}
