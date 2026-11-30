package vn.sacompay.chat.api;

import static org.assertj.core.api.Assertions.*;

import tools.jackson.databind.*;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.support.ActionType;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

class InboundMessageTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void canonicalHashMatchesLegacyRawObjectHashAndPreservesPresence() throws Exception {
        String[] bodies = {
            "{\"clientMessageId\":\"a\",\"type\":\"TEXT\",\"text\":\"500k\"}",
            "{\"text\":\"500k\",\"type\":\"TEXT\",\"clientMessageId\":\"a\",\"image\":null}",
            "{\"clientMessageId\":\"a\",\"type\":\"ACTION\",\"action\":{\"draftId\":\"d\",\"version\":1,\"changes\":{\"amount\":500000}}}",
            "{\"clientMessageId\":\"a\",\"type\":\"ACTION\",\"action\":{\"type\":\"EDIT_DRAFT\",\"draftId\":\"d\",\"version\":1,\"changes\":{\"amount\":500000}}}"
        };
        Set<String> hashes = new HashSet<>();
        for (String body : bodies) {
            InboundMessage result = mapper.readValue(body, InboundMessage.class);
            Object raw = mapper.readValue(body, Object.class);
            String old =
                    HexFormat.of()
                            .formatHex(
                                    MessageDigest.getInstance("SHA-256")
                                            .digest(
                                                    mapper.writeValueAsString(canonical(raw))
                                                            .getBytes(StandardCharsets.UTF_8)));
            assertThat(result.payloadHash()).isEqualTo(old);
            hashes.add(result.payloadHash());
        }
        assertThat(hashes).hasSize(bodies.length);
    }

    @Test
    void omittedActionTypeDefaultsToFormEdit() throws Exception {
        InboundMessage result =
                mapper.readValue(
                        """
            {"clientMessageId":"a","type":"ACTION","action":{"draftId":"d","version":1,"changes":{"amount":500000}}}
            """,
                        InboundMessage.class);
        assertThat(result.message().action().type()).isNull();
        assertThat(result.message().action().effectiveType()).isEqualTo(ActionType.EDIT_DRAFT);
        assertThat(result.message().action().changes().amount()).isEqualTo(500000L);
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
            assertThatThrownBy(() -> mapper.readValue(body, InboundMessage.class))
                    .isInstanceOf(Exception.class);
        }
        assertThatThrownBy(
                        () ->
                                mapper.readValue(
                                        "{\"clientMessageId\":1,\"type\":\"TEXT\",\"text\":\"x\"}",
                                        InboundMessage.class))
                .isInstanceOf(Exception.class);
    }

    private static Object canonical(Object value) {
        if (value instanceof Map<?, ?> map) {
            TreeMap<String, Object> result = new TreeMap<>();
            map.forEach((key, item) -> result.put(key.toString(), canonical(item)));
            return result;
        }
        if (value instanceof List<?> list)
            return list.stream().map(InboundMessageTest::canonical).toList();
        return value;
    }
}
