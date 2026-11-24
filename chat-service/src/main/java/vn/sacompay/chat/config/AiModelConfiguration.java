package vn.sacompay.chat.config;

import vn.sacompay.chat.ai.UnderstandModel;
import vn.sacompay.chat.support.Json;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;

@Configuration
public class AiModelConfiguration {
    @Bean
    UnderstandModel understandModel(
            Json json,
            @Value("${chat.ai-url}") String url,
            @Value("${chat.ai-key}") String key,
            @Value("${chat.ai-provider:contract}") String provider,
            @Value("${chat.ai-model:qwen2.5:1.5b}") String model,
            @Value("${chat.ai-timeout-ms}") long timeout) {
        return new UnderstandModel(json, url, key, timeout, provider, model);
    }
}
