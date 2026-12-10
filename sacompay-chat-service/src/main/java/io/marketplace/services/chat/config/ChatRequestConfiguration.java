package io.marketplace.services.chat.config;

import io.marketplace.services.chat.api.request.ChatRequestConverter;

import lombok.RequiredArgsConstructor;

import org.jspecify.annotations.NullMarked;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.HttpMessageConverters;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
@NullMarked
public class ChatRequestConfiguration implements WebMvcConfigurer {
    private final ChatRequestConverter chatRequestConverter;

    @Override
    public void configureMessageConverters(HttpMessageConverters.ServerBuilder builder) {
        builder.configureMessageConvertersList(
                converters -> {
                    converters.remove(chatRequestConverter);
                    converters.addFirst(chatRequestConverter);
                });
    }
}
