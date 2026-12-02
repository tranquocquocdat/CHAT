package io.marketplace.services.chat.config;

import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.service.client.ai.UnderstandModel;
import io.marketplace.services.chat.utils.Json;
import java.net.URI;
import java.util.Set;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;

@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiModelConfiguration {
    @Bean
    UnderstandModel understandModel(Json json, AiProperties settings) {
        boolean local = settings.provider() == AiProperties.Provider.OLLAMA;
        String baseUrl = local ? settings.ollama().baseUrl() : settings.azure().baseUrl();
        String key = local ? "" : settings.azure().key();
        if (!local && (key == null || key.isBlank()))
            throw new IllegalArgumentException(
                    "Set AI_INTERNAL_KEY or chat.ai.azure.key for Azure AI.");
        URI uri = URI.create(baseUrl);
        if (!Set.of("http", "https").contains(uri.getScheme())
                || uri.getHost() == null
                || uri.getUserInfo() != null)
            throw new IllegalArgumentException(
                    "AI base URL must be HTTP(S) without embedded credentials.");
        if (!local
                && !"https".equals(uri.getScheme())
                && !Set.of("127.0.0.1", "localhost", "::1", "[::1]").contains(uri.getHost()))
            throw new IllegalArgumentException(
                    "Azure AI requires HTTPS outside loopback test endpoints.");
        return new UnderstandModel(
                json,
                baseUrl,
                key,
                settings.timeoutMs(),
                local ? AiContract.PROVIDER_OLLAMA : AiContract.PROVIDER_AZURE,
                settings.ollama().model());
    }
}
