package io.marketplace.services.chat.service.client.ai;

import io.marketplace.services.chat.model.ai.response.component.AiResponseQrTransfer;
import io.marketplace.services.chat.model.ai.response.component.AiResponseCandidateFields;
import io.marketplace.services.chat.model.ai.response.component.AiResponseCandidate;
import io.marketplace.services.chat.model.ai.response.UnderstandResponse;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import tools.jackson.databind.ObjectMapper;

class UnderstandResponseTest {
    @Test
    void deserializesTypedCandidatesAndUsesSnakeCaseOnTheWire() throws Exception {
        var json = new ObjectMapper();
        var output =
                json.readValue(
                        """
                {"schema_version":1,"request_id":"r1","intent":"transfer.domestic",
                 "relation":"continue","change_type":"fill","language":"vi",
                 "fields":{"account_no":[{"value":"001234","evidence":"001234","from":"text"}],
                           "amount":[{"value":500000,"evidence":"500k","from":"text"}]},
                 "safety":{"prompt_attack":false,"location":"text"},
                 "image":{"status":"OK","description":"500k"},
                 "meta":{"prompt_version":"p1"},"future_extension":true}
                """,
                        UnderstandResponse.class);
        assertEquals("r1", output.request_id());
        assertEquals("fill", output.change_type());
        assertEquals("001234", output.fields().accountNo().getFirst().value());
        var amount = output.fields().amount().getFirst();
        assertEquals(500000L, amount.value());
        assertEquals("500k", amount.evidence());
        assertEquals("text", amount.from());
        assertFalse(output.promptAttack());
        assertEquals("p1", output.meta().prompt_version());
        assertEquals("OK", output.imageStatus());
        assertSame(output, new AiClient.Answer(output, null).body());
        var tree = json.readTree(json.writeValueAsString(output));
        assertTrue(tree.has("change_type"));
        assertFalse(tree.has("changeType"));
    }

    @Test
    void candidateListsAreImmutableAndMissingFieldsAreEmpty() {
        var values = new ArrayList<>(List.of(new AiResponseCandidate<>(500000L, "500k", "text")));
        var fields = new AiResponseCandidateFields(null, null, null, values, null);
        values.clear();
        assertEquals(1, fields.amount().size());
        assertThrows(UnsupportedOperationException.class, () -> fields.amount().clear());
        assertTrue(fields.bank().isEmpty());
        assertTrue(fields.phoneNumber().isEmpty());
        var output =
                new UnderstandResponse(
                        1, "r", "unknown", "other", "none", "vi", null, null, null, null);
        assertTrue(output.fields().amount().isEmpty());
        assertFalse(output.promptAttack());
        assertEquals("", output.imageStatus());
    }

    @Test
    void upstreamQrExtensionPreservesBankBinLeadingZerosAndOptionalAmount() throws Exception {
        var json = new ObjectMapper();
        var output =
                json.readValue(
                        """
                {"schema_version":1,"request_id":"qr-1","intent":"transfer.domestic",
                 "relation":"new","change_type":"fill","language":"vi","fields":{},
                 "image":{"status":"OK","description":"Printed payment details",
                   "qr_status":"VALID_TRANSFER","qr_transfer":{
                     "bank_bin":"970436","account_no":"0012345678",
                     "amount":500000,"reference":"Tien cho"}},
                 "meta":{"prompt_version":"qr-extension"}}
                """,
                        UnderstandResponse.class);
        assertEquals("VALID_TRANSFER", output.image().qrStatus());
        assertEquals("970436", output.image().qrTransfer().bankBin());
        assertEquals("0012345678", output.image().qrTransfer().accountNo());
        assertEquals(500000L, output.image().qrTransfer().amount());
        assertEquals("Tien cho", output.image().qrTransfer().reference());
        var tree = json.valueToTree(output).path("image");
        assertTrue(tree.has("qr_status"));
        assertTrue(tree.path("qr_transfer").has("bank_bin"));
        var withoutAmount = new AiResponseQrTransfer("970436", "0012345678", null, null);
        assertNull(withoutAmount.amount());
    }
}
