package vn.sacompay.chat.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.ai.dto.UnderstandResponse;

import java.math.BigDecimal;

class UnderstandingValueTest {
    @Test
    void numericCandidatesPreserveExactAmountsWithoutRounding() {
        assertThat(new UnderstandResponse.Candidate<>(500000L, "500k", "text").amountValue())
                .isEqualTo(500000L);
        assertThat(
                        new UnderstandResponse.Candidate<>(
                                        new BigDecimal("500000.0"), "500k", "text")
                                .amountValue())
                .isEqualTo(500000L);
        assertThat(
                        new UnderstandResponse.Candidate<>(
                                        new BigDecimal("500000.5"), "500k", "text")
                                .amountValue())
                .isNull();
        assertThat(
                        new UnderstandResponse.Candidate<>(
                                        new BigDecimal("9223372036854775808"), "", "text")
                                .amountValue())
                .isNull();
        assertThat(
                        new UnderstandResponse.Candidate<>("0123456789", "0123456789", "text")
                                .textValue())
                .isEqualTo("0123456789");
    }

    @Test
    void absentOptionalDataHasSafeDefaultsAndImageFilteringKeepsOriginal() {
        var response =
                new UnderstandResponse(
                        1,
                        "r",
                        "transfer.domestic",
                        "continue",
                        "fill",
                        "vi",
                        null,
                        null,
                        new UnderstandResponse.Image("OK", "500k"),
                        null,
                        null);
        assertThat(response.candidates("amount")).isEmpty();
        assertThat(response.promptAttack()).isFalse();
        assertThat(response.withoutImage().imageStatus()).isEmpty();
        assertThat(response.imageStatus()).isEqualTo("OK");
        assertThat(
                        response.withFields(UnderstandResponse.CandidateFields.empty())
                                .imageDescription())
                .isEqualTo("500k");
    }
}
