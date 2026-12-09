package io.marketplace.services.chat.controller;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.repository.ChatRepository;
import io.marketplace.services.chat.repository.ChatTurnRepository;
import io.marketplace.services.chat.repository.TransactionResultRepository;
import io.marketplace.services.chat.service.ChatService;
import io.marketplace.services.chat.service.DraftEditService;
import io.marketplace.services.chat.service.TransactionResultService;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;

class GeneratedResponseUsageTest {
    @Test
    void servicesReturnOpenApiResponsesDirectly() {
        for (Class<? extends Object> type :
                List.of(
                        ChatRepository.class,
                        ChatTurnRepository.class,
                        TransactionResultRepository.class,
                        ChatService.class,
                        DraftEditService.class,
                        TransactionResultService.class)) {
            for (Method method : type.getDeclaredMethods()) {
                if (Set.of("OpenChatResponse", "SendResponse", "HistoryPage")
                        .contains(method.getReturnType().getSimpleName())) {
                    assertThat(method.getReturnType().getPackageName())
                            .isEqualTo("io.marketplace.services.chat.model.api");
                }
            }
        }
    }
}
