package io.marketplace.services.chat;

import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.service.validation.DraftActions;

import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.util.Locale;

/** Real message bundles for plain unit tests that construct services outside Spring. */
public final class TestServices {
    private TestServices() {}

    public static MessageService messages() {
        var source = new ResourceBundleMessageSource();
        source.setBasename("messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
        return new MessageService(source);
    }

    public static DraftActions draftActions() {
        return new DraftActions(messages());
    }
}
