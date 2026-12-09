package io.marketplace.services.chat.controller;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.api.request.ChatRequestConverter;
import io.marketplace.services.chat.api.request.InboundMessage;
import io.marketplace.services.chat.api.request.InboundMessageContext;
import io.marketplace.services.chat.api.request.InboundRequestJson;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.utils.CanonicalPayload;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.MockHttpInputMessage;

import tools.jackson.databind.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

class InboundMessageTest {
    private final ObjectMapper mapper = new ObjectMapper();

    private InboundMessage decode(String body) throws Exception {
        InboundMessageContext inboundContext = new InboundMessageContext();
        ChatRequestConverter converter =
                new ChatRequestConverter(
                        new Json(mapper), inboundContext, new InboundRequestJson(new Json(mapper)));
        Object bound =
                converter.read(
                        MessageRequest.class,
                        new MockHttpInputMessage(body.getBytes(StandardCharsets.UTF_8)));
        assertThat(inboundContext.get().message()).isSameAs(bound);
        return inboundContext.get();
    }

    @Test
    void canonicalHashMatchesLegacyRawObjectHashAndPreservesPresence() throws Exception {
        String[] bodies = {
            "{\"clientMessageId\":\"a\",\"type\":\"TEXT\",\"text\":\"500k\"}",
            "{\"text\":\"500k\",\"type\":\"TEXT\",\"clientMessageId\":\"a\",\"image\":null}"
        };
        Set<String> hashes = new HashSet<>();
        for (String body : bodies) {
            InboundMessage result = decode(body);
            Object raw = mapper.readValue(body, Object.class);
            String old =
                    HexFormat.of()
                            .formatHex(
                                    MessageDigest.getInstance("SHA-256")
                                            .digest(
                                                    mapper.writeValueAsString(canonical(raw))
                                                            .getBytes(StandardCharsets.UTF_8)));
            assertThat(result.message().getText()).isEqualTo("500k");
            assertThat(result.payloadHash()).isEqualTo(old);
            hashes.add(result.payloadHash());
        }
        assertThat(hashes).hasSize(bodies.length);
    }

    @Test
    void actionIsRejectedAfterCutover() {
        assertThatThrownBy(() -> decode("{\"clientMessageId\":\"a\",\"type\":\"ACTION\"}"))
                .isInstanceOf(Exception.class);
    }

    @Test
    void rawCanonicalHashRetainsLegacyNumericSerializationAndKeyOrder() throws Exception {
        for (String body :
                new String[] {
                    "{\"b\":[1.0,1e3,5000000000,null],\"a\":{\"z\":1,\"a\":\"01\"}}",
                    "{\"a\":{\"a\":\"01\",\"z\":1},\"b\":[1.0,1000.0,5000000000,null]}"
                }) {
            String expected =
                    HexFormat.of()
                            .formatHex(
                                    MessageDigest.getInstance("SHA-256")
                                            .digest(
                                                    mapper.writeValueAsString(
                                                                    canonical(
                                                                            mapper.readValue(
                                                                                    body,
                                                                                    Object.class)))
                                                            .getBytes(StandardCharsets.UTF_8)));
            assertThat(CanonicalPayload.hash(mapper.readTree(body), mapper)).isEqualTo(expected);
        }
    }

    @Test
    void rejectsCoercionUnknownFieldsAndNullEditValues() {
        for (String action :
                new String[] {
                    "{\"draftId\":\"d\",\"version\":\"1\",\"option_ref\":\"r\"}",
                    "{\"draftId\":\"d\",\"version\":1.5,\"option_ref\":\"r\"}",
                    "{\"type\":0,\"draftId\":\"d\",\"version\":1,\"option_ref\":\"r\"}",
                    "{\"type\":\"SELECT_OPTION\",\"draftId\":\"d\",\"version\":1,\"option_ref\":\"r\"}",
                    "{\"draftId\":\"d\",\"version\":1,\"option_ref\":\"r\"}",
                    "{\"type\":\"EDIT_DRAFT\",\"draftId\":\"d\",\"version\":1,\"changes\":{\"amount\":\"500\"}}",
                    "{\"type\":\"EDIT_DRAFT\",\"draftId\":\"d\",\"version\":1,\"changes\":{\"amount\":1.5}}",
                    "{\"type\":\"EDIT_DRAFT\",\"draftId\":\"d\",\"version\":1,\"changes\":{\"reference\":null}}",
                    "{\"type\":\"EDIT_DRAFT\",\"draftId\":\"d\",\"version\":1,\"changes\":{\"unknown\":\"x\"}}"
                }) {
            String body =
                    "{\"clientMessageId\":\"a\",\"type\":\"ACTION\",\"action\":" + action + "}";
            assertThatThrownBy(() -> decode(body)).isInstanceOf(Exception.class);
        }
        assertThatThrownBy(() -> decode("{\"clientMessageId\":1,\"type\":\"TEXT\",\"text\":\"x\"}"))
                .isInstanceOf(Exception.class);
    }

    private static Object canonical(Object value) {
        if (value instanceof Map<?, ?> map) {
            TreeMap<String, Object> result = new TreeMap<>();
            map.forEach((key, item) -> result.put(key.toString(), canonical(item)));
            return result;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(InboundMessageTest::canonical).toList();
        }
        return value;
    }
}
