package io.marketplace.services.chat.client.ai;

import static org.junit.jupiter.api.Assertions.*;

import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.ai.response.component.AiResponseBankResolution;
import io.marketplace.services.chat.client.ai.response.component.AiResponseCandidate;
import io.marketplace.services.chat.client.ai.response.component.AiResponseCandidateFields;
import io.marketplace.services.chat.client.ai.response.component.AiResponseQrTransfer;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

class UnderstandResponseTest {
    @Test
    void bankResolutionUsesMixedCaseContractAndPreservesNullableCodeAndEvidence() throws Exception {
        ObjectMapper json = new ObjectMapper();
        UnderstandResponse output =
                json.readValue(
                        """
                {"bank_resolutions":[{"bankCode":"970436","status":"resolved",
                  "account_no":"0012345678","directory_version":1,"future":true,
                  "evidence":[{"source_type":"qr_bin","source_id":"img_A","value":"970436","future":true}]},
                 {"bankCode":null,"status":"ambiguous","account_no":"0000000001"}]}
                """,
                        UnderstandResponse.class);
        AiResponseBankResolution resolution = output.bank_resolutions().getFirst();
        assertEquals("970436", resolution.bankCode());
        assertEquals("0012345678", resolution.account_no());
        assertEquals(1, resolution.directory_version());
        assertEquals("qr_bin", resolution.evidence().getFirst().source_type());
        assertEquals("img_A", resolution.evidence().getFirst().source_id());
        assertNull(output.bank_resolutions().get(1).bankCode());
        assertThrows(UnsupportedOperationException.class, () -> output.bank_resolutions().clear());
        JsonNode tree = json.readTree(json.writeValueAsString(output));
        assertTrue(tree.path("bank_resolutions").get(0).has("bankCode"));
        assertFalse(tree.path("bank_resolutions").get(0).has("bank_code"));
    }

    @Test
    void deserializesTypedCandidatesAndUsesSnakeCaseOnTheWire() throws Exception {
        ObjectMapper json = new ObjectMapper();
        UnderstandResponse output =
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
        io.marketplace.services.chat.client.ai.response.component.@NotNull @Valid
                        AiResponseCandidate<
                        Long>
                amount = output.fields().amount().getFirst();
        assertEquals(500000L, amount.value());
        assertEquals("500k", amount.evidence());
        assertEquals("text", amount.from());
        assertFalse(output.promptAttack());
        assertEquals("p1", output.meta().prompt_version());
        assertEquals("OK", output.imageStatus());
        assertSame(output, new AiClient.Answer(output, null).body());
        JsonNode tree = json.readTree(json.writeValueAsString(output));
        assertTrue(tree.has("change_type"));
        assertFalse(tree.has("changeType"));
    }

    @Test
    void candidateListsAreImmutableAndMissingFieldsAreEmpty() {
        ArrayList<AiResponseCandidate<Long>> values =
                new ArrayList<>(List.of(new AiResponseCandidate<>(500000L, "500k", "text")));
        AiResponseCandidateFields fields =
                new AiResponseCandidateFields(null, null, null, values, null);
        values.clear();
        assertEquals(1, fields.amount().size());
        assertThrows(UnsupportedOperationException.class, () -> fields.amount().clear());
        assertTrue(fields.bank().isEmpty());
        assertTrue(fields.phoneNumber().isEmpty());
        UnderstandResponse output =
                UnderstandResponse.builder()
                        .schema_version(1)
                        .request_id("r")
                        .intent("unknown")
                        .relation("other")
                        .change_type("none")
                        .language("vi")
                        .fields(null)
                        .safety(null)
                        .image(null)
                        .meta(null)
                        .build();
        assertTrue(output.fields().amount().isEmpty());
        assertFalse(output.promptAttack());
        assertEquals("", output.imageStatus());
    }

    @Test
    void upstreamQrExtensionPreservesBankBinLeadingZerosAndOptionalAmount() throws Exception {
        ObjectMapper json = new ObjectMapper();
        UnderstandResponse output =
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
        JsonNode tree = json.valueToTree(output).path("image");
        assertTrue(tree.has("qr_status"));
        assertTrue(tree.path("qr_transfer").has("bank_bin"));
        AiResponseQrTransfer withoutAmount =
                new AiResponseQrTransfer("970436", "0012345678", null, null);
        assertNull(withoutAmount.amount());
    }
}
