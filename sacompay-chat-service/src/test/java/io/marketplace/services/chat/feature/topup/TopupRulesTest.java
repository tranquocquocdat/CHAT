package io.marketplace.services.chat.feature.topup;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.client.banking.mock.FixturePhoneProviders;
import io.marketplace.services.chat.client.banking.mock.TestTopupCatalog;
import io.marketplace.services.chat.client.banking.response.MobileProvider;
import io.marketplace.services.chat.client.banking.response.TopupCatalog;
import io.marketplace.services.chat.common.exception.BankingFailure;
import io.marketplace.services.chat.utils.PhoneNumbers;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

class TopupRulesTest {
    @ParameterizedTest
    @ValueSource(
            strings = {
                "0981234567",
                " 0981234567 ",
                "+84 98 123 4567",
                "84 98 123 4567",
                "0084 98 123 4567",
                "(098) 123-4567",
                "098.123.4567",
                "\u00a0+84\u202f98\u202f123\u202f4567\u00a0",
                "\u20280981234567\u2029"
            })
    void normalizesDomesticAndInternationalPhoneFormats(String input) {
        assertThat(PhoneNumbers.normalize(input)).isEqualTo("0981234567");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                " ",
                "098123456",
                "09812345678",
                "01621234567",
                "0241234567",
                "981234567",
                "+85 98 123 4567",
                "0085 98 123 4567",
                "+84 0981234567",
                "phone 0981234567",
                "0981234567 ext 12",
                "098/1234567",
                "098abc4567",
                "0981234567,0912345678",
                "098\u200b1234567"
            })
    void rejectsMalformedAndNonMobileNumbers(String input) {
        assertThat(PhoneNumbers.normalize(input)).isNull();
    }

    @ParameterizedTest
    @CsvSource({
        "VIETTEL,Viettel,032 033 034 035 036 037 038 039 086 095 096 097 098",
        "VINAPHONE,VinaPhone,081 082 083 084 085 088 091 094",
        "MOBIFONE,MobiFone,070 076 077 078 079 089 090 093",
        "VIETNAMOBILE,Vietnamobile,052 056 058 092",
        "GMOBILE,Gmobile,059 099"
    })
    void resolvesEveryPrefixInTheFiveNetworkFixture(String code, String name, String prefixes) {
        for (String prefix : prefixes.split(" ")) {
            String phone = prefix + "1234567";
            assertThat(FixturePhoneProviders.provider(phone))
                    .as("reference prefix %s", prefix)
                    .isEqualTo(new MobileProvider(code, name));
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {"098", "098not-a-phone", "09812345678", "091234567", "phone 0981234567"})
    void fixtureRequiresAWholeValidPhoneBeforeMatchingPrefix(String input) {
        assertThat(FixturePhoneProviders.provider(input)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0301234567", "0551234567", "0871234567"})
    void fiveNetworkFixtureDoesNotGuessUnsupportedPrefixes(String input) {
        assertThat(FixturePhoneProviders.provider(input)).isNull();
    }

    @Test
    void configDeduplicatesAndNeverInsertsAnAbsentDefault() throws Exception {
        JsonNode data =
                new ObjectMapper()
                        .readTree(
                                """
            [{"dataKey":"TOPUP_SETTING","status":"ACTIVE","isDeleted":false,
              "additionalData":{"TOPUP_PHONE_PACKAGE":"10000|50000|10000|20000",
                                "TOPUP_PHONE_PACKAGE_DEFAULT":"100000","TOPUP_PHONE_FEE":"0"}}]
            """);
        TopupCatalog catalog = TestTopupCatalog.parse(data);
        assertThat(catalog.amounts()).containsExactly(10000L, 20000L, 50000L);
        assertThat(catalog.defaultAmount()).isNull();
        ((ObjectNode) data.get(0)).put("status", "INACTIVE");
        assertThatThrownBy(() -> TestTopupCatalog.parse(data)).isInstanceOf(BankingFailure.class);
        assertThat(TestTopupCatalog.create().amounts()).contains(100000L);
        assertThat(TestTopupCatalog.create().defaultAmount()).isEqualTo(100000L);
    }

    @Test
    void missingOrInvalidSettingsNeverInventAmountsOrFee() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        assertThatThrownBy(() -> TestTopupCatalog.parse(null)).isInstanceOf(BankingFailure.class);
        assertThatThrownBy(() -> TestTopupCatalog.parse(mapper.createArrayNode()))
                .isInstanceOf(BankingFailure.class);
        for (String settings :
                new String[] {
                    "\"TOPUP_PHONE_PACKAGE\":\"10000|oops\",\"TOPUP_PHONE_FEE\":\"0\"",
                    "\"TOPUP_PHONE_PACKAGE\":\"0\",\"TOPUP_PHONE_FEE\":\"0\"",
                    "\"TOPUP_PHONE_PACKAGE\":\"10000\"",
                    "\"TOPUP_PHONE_PACKAGE\":\"10000\",\"TOPUP_PHONE_FEE\":\"invalid\""
                }) {
            JsonNode data =
                    mapper.readTree(
                            "[{\"dataKey\":\"TOPUP_SETTING\",\"status\":\"ACTIVE\","
                                    + "\"isDeleted\":false,\"additionalData\":{"
                                    + settings
                                    + "}}]");
            assertThatThrownBy(() -> TestTopupCatalog.parse(data))
                    .isInstanceOf(BankingFailure.class);
        }
    }
}
