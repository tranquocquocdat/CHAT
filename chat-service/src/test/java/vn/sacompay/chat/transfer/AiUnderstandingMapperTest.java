package vn.sacompay.chat.transfer;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.sacompay.chat.ai.UnderstandModel;

class AiUnderstandingMapperTest {
    @Test
    void mapsAiContractWithoutLosingEvidenceOrAccountLeadingZeros() {
        var amounts =
                new ArrayList<>(List.of(new UnderstandModel.Candidate(500000L, "500k", "text")));
        var fields = new LinkedHashMap<String, List<UnderstandModel.Candidate>>();
        fields.put("amount", amounts);
        fields.put(
                "account_no", List.of(new UnderstandModel.Candidate("001234", "001234", "text")));
        var wire =
                new UnderstandModel.Understanding(
                        1,
                        "request-1",
                        "transfer.domestic",
                        "continue",
                        "fill",
                        "vi",
                        fields,
                        new UnderstandModel.Safety(true, "image"),
                        new UnderstandModel.Image("OK", "500k"),
                        new UnderstandModel.Meta("prompt-1"),
                        new UnderstandModel.Objection("bank", "wrong", "sai ngân hàng"));

        var result = AiUnderstandingMapper.toModel(wire);

        assertEquals("request-1", result.requestId());
        assertEquals(1, result.schemaVersion());
        assertEquals("transfer.domestic", result.intent());
        assertEquals("continue", result.relation());
        assertEquals("fill", result.changeType());
        assertEquals("vi", result.language());
        assertEquals("prompt-1", result.promptVersion());
        assertEquals(500000L, result.candidates("amount").getFirst().amountValue());
        assertEquals("500k", result.candidates("amount").getFirst().evidence());
        assertEquals("text", result.candidates("amount").getFirst().from());
        assertEquals("001234", result.candidates("account_no").getFirst().textValue());
        assertEquals("bank", result.objection().field());
        assertEquals("wrong", result.objection().claim());
        assertEquals("sai ngân hàng", result.objection().evidence());
        assertTrue(result.promptAttack());
        assertEquals("image", result.safety().location());
        assertEquals("OK", result.imageStatus());
        assertEquals("500k", result.imageDescription());
        assertEquals("", result.withoutImage().imageStatus());
        assertEquals(result.fields(), result.withoutImage().fields());
        assertEquals("OK", result.imageStatus());
        amounts.clear();
        assertEquals(1, result.candidates("amount").size());
        assertThrows(
                UnsupportedOperationException.class, () -> result.candidates("amount").clear());
        assertTrue(result.withFields(java.util.Map.of()).fields().isEmpty());
        assertFalse(result.fields().isEmpty());
    }

    @Test
    void preservesAbsentOptionalValuesAndDoesNotCoerceUnverifiedAmounts() {
        assertNull(AiUnderstandingMapper.toModel(null));
        var wire =
                new UnderstandModel.Understanding(
                        1, "r", "unknown", null, null, null, null, null, null, null, null);
        var result = AiUnderstandingMapper.toModel(wire);
        assertTrue(result.candidates("amount").isEmpty());
        assertFalse(result.promptAttack());
        assertEquals("", result.imageStatus());
        assertEquals("", result.imageDescription());
        assertNull(result.promptVersion());
        assertNull(new TransferUnderstanding.Candidate("500k", "500k", "text").amountValue());
        assertNull(new TransferUnderstanding.Candidate(0.5, "0.5", "text").amountValue());
    }
}
