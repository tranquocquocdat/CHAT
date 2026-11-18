package vn.sacompay.chat.config;

import java.util.*;

@org.springframework.context.annotation.Configuration
public class ChatLocaleConfiguration {
    @org.springframework.context.annotation.Bean
    org.springframework.web.servlet.LocaleResolver localeResolver() {
        var resolver = new org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver();
        resolver.setDefaultLocale(Locale.forLanguageTag("vi"));
        resolver.setSupportedLocales(List.of(Locale.forLanguageTag("vi"), Locale.ENGLISH));
        return resolver;
    }
}
