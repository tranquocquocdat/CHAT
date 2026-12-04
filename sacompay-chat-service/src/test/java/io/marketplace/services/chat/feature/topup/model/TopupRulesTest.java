package io.marketplace.services.chat.feature.topup.model;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.TestTopupCatalog;
import io.marketplace.services.chat.common.exception.BankingFailure;
import io.marketplace.services.chat.service.mock.FixturePhoneProviders;
import io.marketplace.services.chat.utils.PhoneNumbers;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

class TopupRulesTest {
    @Test
    void normalizesPhoneAndResolvesProvider() {
        assertThat(PhoneNumbers.normalize("+84 98 123 4567")).isEqualTo("0981234567");
        assertThat(PhoneNumbers.normalize("09812345678")).isNull();
        assertThat(PhoneNumbers.normalize("phone 0981234567")).isNull();
        assertThat(FixturePhoneProviders.provider("0981234567").name()).isEqualTo("Viettel");
        assertThat(FixturePhoneProviders.provider("0912345678").name()).isEqualTo("VinaPhone");
    }

    @Test
    void configDeduplicatesAndNeverInsertsAnAbsentDefault() throws Exception {
        var data =
                new ObjectMapper()
                        .readTree(
                                """
            [{"dataKey":"TOPUP_SETTING","status":"ACTIVE","isDeleted":false,
              "additionalData":{"TOPUP_PHONE_PACKAGE":"10000|50000|10000|20000",
                                "TOPUP_PHONE_PACKAGE_DEFAULT":"100000","TOPUP_PHONE_FEE":"0"}}]
            """);
        var catalog = TopupCatalog.parse(data);
        assertThat(catalog.amounts()).containsExactly(10000L, 20000L, 50000L);
        assertThat(catalog.defaultAmount()).isNull();
        ((ObjectNode) data.get(0)).put("status", "INACTIVE");
        assertThatThrownBy(() -> TopupCatalog.parse(data)).isInstanceOf(BankingFailure.class);
        assertThat(TestTopupCatalog.create().amounts()).contains(100000L);
        assertThat(TestTopupCatalog.create().defaultAmount()).isEqualTo(100000L);
    }

    @Test
    void missingOrInvalidSettingsNeverInventAmountsOrFee() throws Exception {
        var mapper = new ObjectMapper();
        assertThatThrownBy(() -> TopupCatalog.parse(null)).isInstanceOf(BankingFailure.class);
        assertThatThrownBy(() -> TopupCatalog.parse(mapper.createArrayNode()))
                .isInstanceOf(BankingFailure.class);
        for (String settings :
                new String[] {
                    "\"TOPUP_PHONE_PACKAGE\":\"10000|oops\",\"TOPUP_PHONE_FEE\":\"0\"",
                    "\"TOPUP_PHONE_PACKAGE\":\"0\",\"TOPUP_PHONE_FEE\":\"0\"",
                    "\"TOPUP_PHONE_PACKAGE\":\"10000\"",
                    "\"TOPUP_PHONE_PACKAGE\":\"10000\",\"TOPUP_PHONE_FEE\":\"invalid\""
                }) {
            var data =
                    mapper.readTree(
                            "[{\"dataKey\":\"TOPUP_SETTING\",\"status\":\"ACTIVE\","
                                    + "\"isDeleted\":false,\"additionalData\":{"
                                    + settings
                                    + "}}]");
            assertThatThrownBy(() -> TopupCatalog.parse(data)).isInstanceOf(BankingFailure.class);
        }
    }
}
