package io.marketplace.services.chat.config;

import com.sun.net.httpserver.HttpServer;
import io.marketplace.services.chat.model.ai.UnderstandRequest;
import io.marketplace.services.chat.service.client.ai.UnderstandModel;
import io.marketplace.services.chat.utils.Json;
import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;
import static org.assertj.core.api.Assertions.*;
import tools.jackson.databind.ObjectMapper;

class AiProviderConfigurationTest {
    ApplicationContextRunner context() {
        return new ApplicationContextRunner()
                .withInitializer(
                        ctx -> {
                            try {
                                var source =
                                        new YamlPropertySourceLoader()
                                                .load(
                                                        "application",
                                                        new ClassPathResource("application.yml"))
                                                .getFirst();
                                ctx.getEnvironment().getPropertySources().addLast(source);
                            } catch (Exception e) {
                                throw new IllegalStateException(e);
                            }
                        })
                .withBean(Json.class, () -> new Json(new ObjectMapper()))
                .withUserConfiguration(AiModelConfiguration.class);
    }

    @Test
    void yamlDefaultsToAzure() {
        context()
                .withPropertyValues("chat.ai.azure.key=test-only-key")
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed().hasSingleBean(UnderstandModel.class);
                            assertThat(ctx.getEnvironment().getProperty("chat.ai.provider"))
                                    .isEqualTo("azure");
                            assertThat(ctx.getEnvironment().getProperty("chat.ai.azure.base-url"))
                                    .startsWith("https://ai-service.");
                        });
    }

    @Test
    void providerSelectsItsOwnEndpointAndOnlyAzureReceivesAKey() throws Exception {
        for (String provider : List.of("azure", "ollama")) {
            var path = new AtomicReference<String>();
            var key = new AtomicReference<String>();
            var modelName = new AtomicReference<String>();
            var mapper = new ObjectMapper();
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext(
                    "/",
                    exchange -> {
                        path.set(exchange.getRequestURI().getPath());
                        key.set(exchange.getRequestHeaders().getFirst("X-Internal-Key"));
                        var request = mapper.readTree(exchange.getRequestBody());
                        modelName.set(request.path("model").asText());
                        String response =
                                "{\"schema_version\":1,\"request_id\":\"config-test\",\"intent\":\"unknown\",\"relation\":\"other\",\"change_type\":\"none\",\"language\":\"vi\",\"fields\":{},\"meta\":{\"prompt_version\":\"test\"}}";
                        byte[] bytes =
                                mapper.writeValueAsBytes(
                                        provider.equals("ollama")
                                                ? Map.of("message", Map.of("content", response))
                                                : mapper.readTree(response));
                        exchange.sendResponseHeaders(200, bytes.length);
                        exchange.getResponseBody().write(bytes);
                        exchange.close();
                    });
            server.start();
            try {
                String base = "http://127.0.0.1:" + server.getAddress().getPort();
                context()
                        .withPropertyValues(
                                "chat.ai.provider=" + provider,
                                "chat.ai.azure.base-url="
                                        + (provider.equals("azure") ? base : "http://127.0.0.1:1"),
                                "chat.ai.azure.key=azure-private-test-key",
                                "chat.ai.ollama.base-url="
                                        + (provider.equals("ollama") ? base : "http://127.0.0.1:1"),
                                "chat.ai.ollama.model=configured-local-model")
                        .run(
                                ctx -> {
                                    assertThat(ctx).hasNotFailed();
                                    var payload =
                                            new UnderstandRequest(
                                                    1,
                                                    "config-test",
                                                    "turn",
                                                    "vi",
                                                    List.of("unknown"),
                                                    new UnderstandRequest.Message("Xin chào", null),
                                                    null,
                                                    new UnderstandRequest.History("", List.of()));
                                    assertThat(
                                                    ctx.getBean(UnderstandModel.class)
                                                            .call(
                                                                    new UnderstandModel.Request(
                                                                            payload))
                                                            .getResult()
                                                            .getOutput()
                                                            .intent())
                                            .isEqualTo("unknown");
                                    assertThat(path)
                                            .hasValue(
                                                    provider.equals("azure")
                                                            ? "/internal/ai/v1/understand"
                                                            : "/api/chat");
                                    if (provider.equals("azure"))
                                        assertThat(key).hasValue("azure-private-test-key");
                                    else {
                                        assertThat(key.get()).isNull();
                                        assertThat(modelName).hasValue("configured-local-model");
                                    }
                                });
            } finally {
                server.stop(0);
            }
        }
    }

    @Test
    void azureRequiresAKeyButOllamaDoesNot() {
        context()
                .withPropertyValues("chat.ai.provider=azure", "chat.ai.azure.key=")
                .run(ctx -> assertThat(ctx).hasFailed());
        context()
                .withPropertyValues("chat.ai.provider=ollama", "chat.ai.azure.key=")
                .run(ctx -> assertThat(ctx).hasNotFailed());
        context()
                .withPropertyValues("chat.ai.provider=unsupported")
                .run(ctx -> assertThat(ctx).hasFailed());
        context()
                .withPropertyValues(
                        "chat.ai.provider=azure",
                        "chat.ai.azure.key=test-key",
                        "chat.ai.azure.base-url=http://remote.example")
                .run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void enabledAccessorHasPositiveMeaning() {
        assertThat(ChatConfiguration.builder().enabled(true).build().isEnabled()).isTrue();
        assertThat(ChatConfiguration.builder().enabled(false).build().isEnabled()).isFalse();
    }
}
