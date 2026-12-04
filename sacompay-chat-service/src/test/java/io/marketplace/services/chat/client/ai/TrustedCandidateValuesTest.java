package io.marketplace.services.chat.client.ai;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.client.ai.mapper.AiResponseMapper;
import io.marketplace.services.chat.client.ai.response.component.AiResponseCandidate;

import org.junit.jupiter.api.Test;

import java.util.List;

class TrustedCandidateValuesTest {
    @Test
    void usesTypedAiValuesWithoutReparsingEvidence() {
        assertThat(AiResponseMapper.amount(List.of(new AiResponseCandidate<>(500000L, null, null))))
                .isEqualTo(500000L);
        assertThat(
                        AiResponseMapper.account(
                                List.of(new AiResponseCandidate<>("0012345678", null, null))))
                .isEqualTo("0012345678");
    }
}
