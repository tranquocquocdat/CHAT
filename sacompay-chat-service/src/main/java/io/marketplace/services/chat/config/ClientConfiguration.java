package io.marketplace.services.chat.config;

import io.marketplace.services.chat.client.ai.AiHttpClient;
import io.marketplace.services.chat.client.ai.mapper.UnderstandRequestMapper;
import io.marketplace.services.chat.orchestrator.ConversationHandlerRegistry;
import io.marketplace.services.chat.utils.Json;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;

import java.net.URI;
import java.util.Set;

@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class ClientConfiguration {
    @Bean
    UnderstandRequestMapper understandRequestMapper(ConversationHandlerRegistry handlers) {
        return new UnderstandRequestMapper(handlers.enabledIntents());
    }

    @Bean
    AiHttpClient aiHttpClient(Json json, AiProperties settings) {
        String baseUrl = settings.azure().baseUrl();
        String key = settings.azure().key();
        if (key == null || key.isBlank())
            throw new IllegalArgumentException(
                    "Set AI_INTERNAL_KEY or chat.ai.azure.key for Azure AI.");
        URI uri = URI.create(baseUrl);
        if (!Set.of("http", "https").contains(uri.getScheme())
                || uri.getHost() == null
                || uri.getUserInfo() != null)
            throw new IllegalArgumentException(
                    "AI base URL must be HTTP(S) without embedded credentials.");
        if (!"https".equals(uri.getScheme())
                && !Set.of("127.0.0.1", "localhost", "::1", "[::1]").contains(uri.getHost()))
            throw new IllegalArgumentException(
                    "Azure AI requires HTTPS outside loopback test endpoints.");
        return new AiHttpClient(json, baseUrl, key, settings.timeoutMs());
    }
}
