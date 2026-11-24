package vn.sacompay.chat.topup;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.transfer.AmountParser;

class TopupRulesTest {
    @Test
    void phoneEvidenceKeepsZeroAndCannotBecomeAnAmount() {
        assertThat(PhoneNumbers.normalize("+84 98 123 4567")).isEqualTo("0981234567");
        assertThat(PhoneNumbers.normalize("09812345678")).isNull();
        assertThat(PhoneNumbers.normalize("phone 0981234567")).isNull();
        assertThat(PhoneNumbers.matching("Nạp 50k cho số 0981234567"))
                .containsExactly("0981234567");
        assertThat(
                        AmountParser.evidenceAmount(
                                PhoneNumbers.withoutPhones("Nạp 50k cho số 0981234567")))
                .hasValue(50000);
        assertThat(AmountParser.evidenceAmount(PhoneNumbers.withoutPhones("0981234567"))).isEmpty();
        assertThat(PhoneNumbers.matching("0981234567 hoặc 0912345678")).hasSize(2);
        assertThat(PhoneNumbers.provider("0981234567").name()).isEqualTo("Viettel");
        assertThat(PhoneNumbers.provider("0912345678").name()).isEqualTo("VinaPhone");
    }

    @Test
    void configDeduplicatesAndNeverInsertsAnAbsentDefault() throws Exception {
        var data =
                new ObjectMapper()
                        .readTree(
                                """
            [{"dataKey":"TOPUP_SETTING","status":"ACTIVE","isDeleted":false,
              "additionalData":{"TOPUP_PHONE_PACKAGE":"10000|50000|10000|20000",
                                "TOPUP_PHONE_PACKAGE_DEFAULT":"100000"}}]
            """);
        var catalog = TopupCatalog.parse(data);
        assertThat(catalog.amounts()).containsExactly(10000L, 20000L, 50000L);
        assertThat(catalog.defaultAmount()).isNull();
        assertThat(catalog.fallback()).isFalse();
        ((com.fasterxml.jackson.databind.node.ObjectNode) data.get(0)).put("status", "INACTIVE");
        assertThat(TopupCatalog.parse(data).fallback()).isTrue();
        assertThat(TopupCatalog.parse(data).amounts())
                .containsExactly(30000L, 50000L, 100000L, 200000L, 500000L);
        assertThat(TopupCatalog.demo().amounts()).contains(100000L);
        assertThat(TopupCatalog.demo().defaultAmount()).isEqualTo(100000L);
    }
}
