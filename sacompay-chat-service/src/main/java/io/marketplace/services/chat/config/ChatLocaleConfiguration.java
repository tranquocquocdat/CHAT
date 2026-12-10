package io.marketplace.services.chat.config;

import io.marketplace.services.chat.api.request.RequestContext;
import io.marketplace.services.chat.common.constant.ChatProtocol;

import jakarta.servlet.http.HttpServletRequest;

import org.jspecify.annotations.NullMarked;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import java.util.Locale;

@Configuration
@NullMarked
public class ChatLocaleConfiguration {
    @Bean
    LocaleResolver localeResolver() {
        return new AcceptHeaderLocaleResolver() {
            @Override
            public Locale resolveLocale(HttpServletRequest request) {
                if (request.getAttribute(RequestContext.ATTRIBUTE)
                        instanceof RequestContext context) {
                    return Locale.forLanguageTag(context.languageCode());
                }
                return Locale.forLanguageTag(ChatProtocol.LANGUAGE_VI);
            }
        };
    }
}
