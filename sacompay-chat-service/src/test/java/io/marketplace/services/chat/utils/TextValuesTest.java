package io.marketplace.services.chat.utils;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;

class TextValuesTest {
    @Test
    void transferContentKeepsCaseAndAllowedPunctuation() {
        assertThat(TextValues.normalizeTransferContent("  Đóng TIỀN   cho mẹ ❤️, mã A/B_1-2. "))
                .isEqualTo("Dong TIEN cho me , ma A/B_1-2.");
        assertThat(TextValues.normalizeTransferContent(null)).isEmpty();
    }

    @Test
    void nameAndAliasNormalizationKeepTheirDifferentMatchingRules() {
        assertThat(TextValues.normalize("  ĐẶNG CƯỜNG  ")).isEqualTo("dang cuong");
        assertThat(TextValues.normalizeAliasInput("Chuyển MẸ")).isEqualTo("chuyển mẹ");
    }

    @Test
    void accountNormalizationPreservesLeadingZerosAndLetters() {
        assertThat(AccountIdentifier.normalize(" 00-123 AB ")).isEqualTo("00123AB");
        assertThat(AccountIdentifier.normalize(null)).isNull();
    }
}
