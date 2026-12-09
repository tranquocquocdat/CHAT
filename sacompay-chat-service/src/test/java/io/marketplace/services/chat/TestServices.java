package io.marketplace.services.chat;

import io.marketplace.services.chat.client.banking.mock.Fixtures;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.feature.topup.TopupDraftUpdater;
import io.marketplace.services.chat.feature.topup.TopupProcessor;
import io.marketplace.services.chat.feature.topup.TopupReplyComposer;
import io.marketplace.services.chat.feature.transfer.TransferDraftUpdater;
import io.marketplace.services.chat.feature.transfer.TransferProcessor;
import io.marketplace.services.chat.feature.transfer.TransferReplyComposer;
import io.marketplace.services.chat.service.validation.DraftActions;

import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.util.Locale;

/** Real message bundles for plain unit tests that construct services outside Spring. */
public final class TestServices {
    private TestServices() {}

    public static MessageService messages() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
        return new MessageService(source);
    }

    public static DraftActions draftActions() {
        return new DraftActions(messages());
    }

    public static TransferProcessor transferProcessor(Fixtures banking) {
        MessageService messages = messages();
        return new TransferProcessor(
                banking,
                banking,
                banking,
                messages,
                new DraftActions(messages),
                new TransferDraftUpdater(banking),
                new TransferReplyComposer(messages));
    }

    public static TopupProcessor topupProcessor(Fixtures banking) {
        MessageService messages = messages();
        return new TopupProcessor(
                banking,
                banking,
                messages,
                new DraftActions(messages),
                new TopupDraftUpdater(),
                new TopupReplyComposer(messages));
    }
}
