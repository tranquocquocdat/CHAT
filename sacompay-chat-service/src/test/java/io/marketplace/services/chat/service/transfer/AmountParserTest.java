package io.marketplace.services.chat.service.transfer;

import io.marketplace.services.chat.utils.AmountParser;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class AmountParserTest {
    @Test
    void parsesWholeShorthandAndRejectsTrailingGarbage() {
        assertThat(AmountParser.parse("1tr2")).hasValue(1200000);
        assertThat(AmountParser.parse("12tr5")).hasValue(12500000);
        assertThat(AmountParser.parse("2 củ")).hasValue(2000000);
        assertThat(AmountParser.parse("1tr2abc")).isEmpty();
        assertThat(AmountParser.parse("1tr2345678")).isEmpty();
    }

    @Test
    void independentlyNormalizesVietnameseAmountsWithoutLosingPrecision() {
        assertThat(AmountParser.parse("500k")).hasValue(500000L);
        assertThat(AmountParser.parse("1,5 triệu")).hasValue(1500000L);
        assertThat(AmountParser.parse("500.000 VND")).hasValue(500000L);
        assertThat(AmountParser.parse("0")).isEmpty();
        assertThat(AmountParser.parse("-500k")).isEmpty();
        assertThat(AmountParser.parse("0,0001k")).isEmpty();
        assertThat(AmountParser.parse("500k và 600k")).isEmpty();
    }
}
