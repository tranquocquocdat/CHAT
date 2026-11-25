package vn.sacompay.chat.config;

import vn.sacompay.chat.support.ChatProtocol;

import java.util.*;

@org.springframework.context.annotation.Configuration
public class ChatLocaleConfiguration {
    @org.springframework.context.annotation.Bean
    org.springframework.web.servlet.LocaleResolver localeResolver() {
        var resolver = new org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver();
        resolver.setDefaultLocale(Locale.forLanguageTag(ChatProtocol.LANGUAGE_VI));
        resolver.setSupportedLocales(
                List.of(Locale.forLanguageTag(ChatProtocol.LANGUAGE_VI), Locale.ENGLISH));
        return resolver;
    }
}
