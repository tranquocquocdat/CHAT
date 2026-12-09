package io.marketplace.services.chat.controller;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.api.request.InboundRequestJson;
import io.marketplace.services.chat.model.api.EditDraftRequest;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class InboundRequestJsonTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final InboundRequestJson requests = new InboundRequestJson(new Json(mapper));

    @Test
    void strictBindingRejectsCoercionAndNullChanges() {
        for (String changes :
                new String[] {
                    "{\"amount\":\"500\"}",
                    "{\"amount\":1.5}",
                    "{\"reference\":null}",
                    "{\"reference\":false}",
                    "{\"unknown\":1}"
                }) {
            JsonNode tree =
                    mapper.readTree(
                            "{\"requestId\":\"id\",\"version\":1,\"changes\":" + changes + "}");
            assertThatThrownBy(() -> requests.read(tree, EditDraftRequest.class))
                    .isInstanceOf(RuntimeException.class);
        }
        for (String body :
                new String[] {
                    "{\"type\":0}",
                    "{\"type\":\"TEXT\",\"text\":123}",
                    "{\"type\":\"TEXT\",\"extra\":1}"
                }) {
            assertThatThrownBy(() -> requests.read(mapper.readTree(body), MessageRequest.class))
                    .isInstanceOf(RuntimeException.class);
        }
    }

    @Test
    void bindsGeneratedModelWithoutChangingSharedMapper() {
        MessageRequest input =
                requests.read(
                        mapper.readTree(
                                "{\"clientMessageId\":\"id\",\"type\":\"TEXT\",\"text\":\"500k\"}"),
                        MessageRequest.class);
        assertThat(input.getText()).isEqualTo("500k");
        assertThat(mapper.readValue("123", String.class)).isEqualTo("123");
    }
}
