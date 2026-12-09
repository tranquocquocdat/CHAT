package io.marketplace.services.chat.controller;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.api.request.InboundMessage;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.EditDraftRequest;
import io.marketplace.services.chat.repository.ChatRepository;
import io.marketplace.services.chat.repository.ChatTurnRepository;
import io.marketplace.services.chat.repository.TransactionResultRepository;
import io.marketplace.services.chat.service.DraftEditService;
import io.marketplace.services.chat.service.LifecycleRequests;
import io.marketplace.services.chat.service.TransactionResultService;
import io.marketplace.services.chat.service.validation.MessageValidator;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

class GeneratedRequestUsageTest {
    @Test
    void generatedEditKeepsTheExistingReplayHashShape() throws Exception {
        Json json = new Json(new ObjectMapper());
        EditDraftRequest request =
                new EditDraftRequest(
                        "00000000-0000-0000-0000-000000000001",
                        1,
                        new DraftChanges().amount(500000L));
        String legacy =
                "{\"requestId\":\"00000000-0000-0000-0000-000000000001\",\"version\":1,\"changes\":{\"amount\":500000}}";
        assertThat(json.write(request)).isEqualTo(legacy);
        String expected =
                HexFormat.of()
                        .formatHex(
                                MessageDigest.getInstance("SHA-256")
                                        .digest(
                                                ("EDIT_DRAFT/chat/draft\n" + legacy)
                                                        .getBytes(StandardCharsets.UTF_8)));
        assertThat(LifecycleRequests.hash(json, "EDIT_DRAFT", "chat", "draft", request))
                .isEqualTo(expected);
    }

    @Test
    void servicesConsumeGeneratedRequestsWithoutDuplicateWireDtos() {
        assertThat(InboundMessage.class.getRecordComponents()[0].getType().getPackageName())
                .isEqualTo("io.marketplace.services.chat.model.api");
        for (Class<? extends Object> type :
                List.of(
                        ChatRepository.class,
                        ChatTurnRepository.class,
                        TransactionResultRepository.class,
                        DraftEditService.class,
                        TransactionResultService.class,
                        MessageValidator.class)) {
            for (Method method : type.getDeclaredMethods()) {
                for (Class<?> parameter : method.getParameterTypes()) {
                    if (Set.of(
                                    "MessageRequest",
                                    "EditDraftRequest",
                                    "UpdateDraftResultRequest",
                                    "DraftChanges")
                            .contains(parameter.getSimpleName())) {
                        assertThat(parameter.getPackageName())
                                .isEqualTo("io.marketplace.services.chat.model.api");
                    }
                }
            }
        }
    }
}
