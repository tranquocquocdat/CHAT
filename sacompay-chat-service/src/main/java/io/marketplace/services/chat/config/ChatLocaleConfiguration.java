package io.marketplace.services.chat.config;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.context.RequestContext;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

@Configuration
public class ChatLocaleConfiguration {
    @Bean
    LocaleResolver localeResolver() {
        var resolver =
                new AcceptHeaderLocaleResolver() {
                    @Override
                    public Locale resolveLocale(HttpServletRequest request) {
                        if (request.getAttribute(RequestContext.ATTRIBUTE)
                                instanceof RequestContext context)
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
