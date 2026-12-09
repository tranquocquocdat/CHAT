package io.marketplace.services.chat.config;

import static org.assertj.core.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;

import io.marketplace.services.chat.client.ai.AiHttpClient;
import io.marketplace.services.chat.client.ai.request.UnderstandRequest;
import io.marketplace.services.chat.client.ai.request.component.AiRequestHistory;
import io.marketplace.services.chat.client.ai.request.component.AiRequestMessage;
import io.marketplace.services.chat.client.storage.ImageStorageClient;
import io.marketplace.services.chat.orchestrator.ConversationHandlerRegistry;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

class AiProviderConfigurationTest {
    @Test
    void storageIsDisabledByDefaultAndAcceptsExternalClientBean() {
        ImageStorageClient externalStorage = org.mockito.Mockito.mock(ImageStorageClient.class);
        context()
                .withPropertyValues(
                        "chat.ai.azure.key=test",
                        "chat.ai.azure.base-url=https://ai.example.internal")
                .withBean(ImageStorageClient.class, () -> externalStorage)
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed().hasSingleBean(ImageStorageClient.class);
                            assertThat(ctx.getBean(ImageStorageClient.class))
                                    .isSameAs(externalStorage);
                            assertThat(ctx.getBean(ImageStorageProperties.class).enabled())
                                    .isFalse();
                        });
    }

    @Test
    void yamlHasNoContextModeSwitch() {
        context()
                .withPropertyValues(
                        "chat.ai.azure.key=test",
                        "chat.ai.azure.base-url=https://ai.example.internal")
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed();
                            assertThat(ctx.getEnvironment().getProperty("chat.ai.context-mode"))
                                    .isNull();
                        });
    }

    ApplicationContextRunner context() {
        return new ApplicationContextRunner()
                .withInitializer(
                        ctx -> {
                            try {
                                PropertySource<?> source =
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
                .withBean(
                        ConversationHandlerRegistry.class,
                        () -> new ConversationHandlerRegistry(List.of()))
                .withUserConfiguration(ClientConfiguration.class);
    }

    @Test
    void yamlDefaultsToAzure() {
        context()
                .withPropertyValues(
                        "chat.ai.azure.key=test-only-key",
                        "chat.ai.azure.base-url=https://ai.example.internal")
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed().hasSingleBean(AiHttpClient.class);
                            assertThat(ctx.getEnvironment().getProperty("chat.ai.provider"))
                                    .isEqualTo("azure");
                            assertThat(ctx.getEnvironment().getProperty("chat.ai.azure.base-url"))
                                    .isEqualTo("https://ai.example.internal");
                        });
    }

    @Test
    void azureSendsBusinessContractAndInternalKey() throws Exception {
        for (String provider : List.of("azure")) {
            AtomicReference<String> path = new AtomicReference<String>();
            AtomicReference<String> key = new AtomicReference<String>();
            AtomicReference<String> requestId = new AtomicReference<String>();
            AtomicReference<String> contentType = new AtomicReference<String>();
            AtomicReference<String> text = new AtomicReference<String>();
            ObjectMapper mapper = new ObjectMapper();
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext(
                    "/",
                    exchange -> {
                        path.set(exchange.getRequestURI().getRawPath());
                        key.set(exchange.getRequestHeaders().getFirst("X-Internal-Key"));
                        requestId.set(exchange.getRequestHeaders().getFirst("X-Request-Id"));
                        contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
                        JsonNode request = mapper.readTree(exchange.getRequestBody());
                        text.set(request.path("message").path("text").asString());
                        String response =
                                "{\"schema_version\":1,\"request_id\":\"config-test\",\"intent\":\"unknown\",\"relation\":\"other\",\"change_type\":\"none\",\"language\":\"vi\",\"fields\":{},\"meta\":{\"prompt_version\":\"test\"}}";
                        byte[] bytes = mapper.writeValueAsBytes(mapper.readTree(response));
                        exchange.sendResponseHeaders(200, bytes.length);
                        exchange.getResponseBody().write(bytes);
                        exchange.close();
                    });
            server.start();
            try {
                String base =
                        "http://127.0.0.1:" + server.getAddress().getPort() + "/tenant%20one///";
                context()
                        .withPropertyValues(
                                "chat.ai.provider=" + provider,
                                "chat.ai.azure.base-url="
                                        + (provider.equals("azure") ? base : "http://127.0.0.1:1"),
                                "chat.ai.azure.key=azure-private-test-key",
                                "chat.ai.provider=azure")
                        .run(
                                ctx -> {
                                    assertThat(ctx).hasNotFailed();
                                    UnderstandRequest payload =
                                            new UnderstandRequest(
                                                    1,
                                                    "config-test",
                                                    "turn",
                                                    "vi",
                                                    List.of("unknown"),
                                                    new AiRequestMessage("Xin chào", null),
                                                    null,
                                                    new AiRequestHistory("", List.of()));
                                    assertThat(
                                                    ctx.getBean(AiHttpClient.class)
                                                            .understand(payload)
                                                            .intent())
                                            .isEqualTo("unknown");
                                    assertThat(path)
                                            .hasValue("/tenant%20one/internal/ai/v1/understand");
                                    assertThat(key).hasValue("azure-private-test-key");
                                    assertThat(requestId).hasValue("config-test");
                                    assertThat(contentType.get()).startsWith("application/json");
                                    assertThat(text).hasValue("Xin chào");
                                });
            } finally {
                server.stop(0);
            }
        }
    }

    @Test
    void azureRequiresAKeyAndRejectsUnsupportedProviders() {
        context()
                .withPropertyValues("chat.ai.provider=azure", "chat.ai.azure.key=")
                .run(ctx -> assertThat(ctx).hasFailed());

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
