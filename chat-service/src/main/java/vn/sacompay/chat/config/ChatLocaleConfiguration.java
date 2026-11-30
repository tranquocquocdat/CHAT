package vn.sacompay.chat.config;

import vn.sacompay.chat.support.ChatProtocol;

import java.util.*;

@org.springframework.context.annotation.Configuration
public class ChatLocaleConfiguration {
    @org.springframework.context.annotation.Bean
    org.springframework.web.servlet.LocaleResolver localeResolver() {
        var resolver =
                new org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver() {
                    @Override
                    public Locale resolveLocale(jakarta.servlet.http.HttpServletRequest request) {
                        if (request.getAttribute(vn.sacompay.chat.api.RequestContext.ATTRIBUTE)
                                instanceof vn.sacompay.chat.api.RequestContext context)
                            return Locale.forLanguageTag(context.languageCode());
                        return Locale.forLanguageTag(ChatProtocol.LANGUAGE_VI);
                    }
                };
        resolver.setDefaultLocale(Locale.forLanguageTag(ChatProtocol.LANGUAGE_VI));
        resolver.setSupportedLocales(
                List.of(Locale.forLanguageTag(ChatProtocol.LANGUAGE_VI), Locale.ENGLISH));
        return resolver;
    }
}
