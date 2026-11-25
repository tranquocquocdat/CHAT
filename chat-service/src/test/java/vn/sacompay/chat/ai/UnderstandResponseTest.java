package vn.sacompay.chat.ai;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.ai.dto.UnderstandResponse;

import java.util.ArrayList;
import java.util.List;

class UnderstandResponseTest {
    @Test
    void deserializesAiJsonDirectlyToSharedChatDto() throws Exception {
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
                 "meta":{"prompt_version":"p1"},
                 "objection":{"field":"bank","claim":"wrong","evidence":"sai bank"}}
                """,
                        UnderstandResponse.class);

        assertEquals("r1", output.request_id());
        assertEquals("fill", output.change_type());
        assertEquals("001234", output.candidates("account_no").getFirst().textValue());
        var amount = output.candidates("amount").getFirst();
        assertEquals(500000L, amount.amountValue());
        assertEquals("500k", amount.evidence());
        assertEquals("text", amount.from());
        assertFalse(output.promptAttack());
        assertEquals("p1", output.meta().prompt_version());
        assertEquals("bank", output.objection().field());
        assertEquals("OK", output.imageStatus());
        assertEquals("", output.withoutImage().imageStatus());
        assertEquals(output.fields(), output.withoutImage().fields());
        var answer = new AiClient.Answer(output, null);
        assertSame(output, answer.body());
        var tree = json.readTree(json.writeValueAsString(output));
        assertTrue(tree.has("change_type"));
        assertFalse(tree.has("changeType"));
    }

    @Test
    void fieldUpdatesDoNotMutateOriginalResponse() {
        var values =
                new ArrayList<>(
                        List.of(new UnderstandResponse.Candidate<>(500000L, "500k", "text")));
        var output =
                new UnderstandResponse(
                        1,
                        "r",
                        "unknown",
                        null,
                        null,
                        null,
                        new UnderstandResponse.CandidateFields(
                                null, null, null, values, null, null),
                        null,
                        null,
                        null,
                        null);
        values.clear();
        assertEquals(1, output.candidates("amount").size());
        assertThrows(
                UnsupportedOperationException.class, () -> output.candidates("amount").clear());
        assertTrue(
                output.withFields(UnderstandResponse.CandidateFields.empty())
                        .candidates("amount")
                        .isEmpty());
        assertEquals(1, output.candidates("amount").size());
    }
}
