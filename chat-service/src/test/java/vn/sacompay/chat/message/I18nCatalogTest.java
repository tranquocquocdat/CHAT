package vn.sacompay.chat.message;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

import java.util.*;

class I18nCatalogTest {
    @AfterEach
    void reset() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void englishUsesTheSameWireCodeWithTranslatedContent() {
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        assertThat(ChatCopy.text("DEMO-ASK-AMOUNT").tbCode()).isEqualTo("DEMO-ASK-AMOUNT");
        assertThat(ChatCopy.text("DEMO-ASK-AMOUNT").content())
                .isEqualTo("How much would you like to transfer?");
        assertThat(ChatCopy.notice("TB-NEW-ACC-1", "warning").content())
                .contains("not in your contacts");
    }

    @Test
    void unsupportedLocaleFallsBackToVietnamese() {
        LocaleContextHolder.setLocale(Locale.FRENCH);
        assertThat(ChatCopy.text("DEMO-ASK-AMOUNT").content())
                .isEqualTo("Quý khách muốn chuyển bao nhiêu?");
    }

    @Test
    void localeDoesNotLeakBetweenThreads() throws Exception {
        try (var threads = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            var english =
                    threads.submit(
                            () -> {
                                try {
                                    LocaleContextHolder.setLocale(Locale.ENGLISH);
                                    return ChatCopy.text("TB-08").content();
                                } finally {
                                    LocaleContextHolder.resetLocaleContext();
                                }
                            });
            var vietnamese =
                    threads.submit(
                            () -> {
                                try {
                                    LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
                                    return ChatCopy.text("TB-08").content();
                                } finally {
                                    LocaleContextHolder.resetLocaleContext();
                                }
                            });
            assertThat(english.get()).isEqualTo("Which bank would you like to transfer to?");
            assertThat(vietnamese.get()).isEqualTo("Quý khách muốn chuyển tới ngân hàng nào?");
        }
    }
}
