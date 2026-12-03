package io.marketplace.services.chat.service.client.ai;

import io.marketplace.services.chat.mapper.CandidateValues;
import io.marketplace.services.chat.model.ai.response.component.AiResponseCandidate;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class TrustedCandidateValuesTest {
    @Test
    void usesTypedAiValuesWithoutReparsingEvidence() {
        assertThat(CandidateValues.amount(List.of(new AiResponseCandidate<>(500000L, null, null))))
                .isEqualTo(500000L);
        assertThat(
                        CandidateValues.account(
                                List.of(new AiResponseCandidate<>("0012345678", null, null))))
                .isEqualTo("0012345678");
    }
}
