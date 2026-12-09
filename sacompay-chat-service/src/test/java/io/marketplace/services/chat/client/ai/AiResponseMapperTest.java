package io.marketplace.services.chat.client.ai;

import static org.assertj.core.api.Assertions.assertThat;

import io.marketplace.services.chat.client.ai.mapper.AiResponseMapper;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.feature.topup.TopupAiFields;
import io.marketplace.services.chat.feature.transfer.TransferAiFields;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

class AiResponseMapperTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void transferProjectionKeepsEvidenceAndLeadingZeroesWithoutPromotingImageName()
            throws Exception {
        UnderstandResponse response =
                json.readValue(
                        """
            {"schema_version":1,"intent":"transfer.domestic","fields":{
              "bank":[{"value":"VCB","evidence":"VCB","from":"text"}],
              "account_no":[{"value":"0012345678","evidence":"0012345678","from":"text"}],
              "amount":[{"value":500000,"evidence":"500k","from":"text"}],
              "reference":[{"value":"tien cho","evidence":"tien cho","from":"text"}],
              "recipient_name_on_image":[{"value":"TEN TREN ANH","evidence":"TEN TREN ANH","from":"image"}]}}
            """,
                        UnderstandResponse.class);
        TransferAiFields fields = AiResponseMapper.transfer(response);
        assertThat(fields.bank()).isSameAs(response.fields().bank());
        assertThat(fields.accountNo().getFirst().value()).isEqualTo("0012345678");
        assertThat(fields.amount().getFirst().value()).isEqualTo(500000L);
        assertThat(fields.amount().getFirst().evidence()).isEqualTo("500k");
        assertThat(json.writeValueAsString(fields))
                .doesNotContain("beneficiary_name", "phone_number", "recipient_name_on_image");
    }

    @Test
    void topupProjectionContainsOnlyItsOwnCandidateFields() throws Exception {
        UnderstandResponse response =
                json.readValue(
                        """
            {"schema_version":1,"intent":"mobile.topup","fields":{
              "phone_number":[{"value":"0981234567","evidence":"0981234567","from":"text"}],
              "amount":[{"value":50000,"evidence":"50k","from":"text"}],
              "bank":[{"value":"VCB","evidence":"VCB","from":"text"}]}}
            """,
                        UnderstandResponse.class);
        TopupAiFields fields = AiResponseMapper.topup(response);
        assertThat(fields.phoneNumber()).isSameAs(response.fields().phoneNumber());
        assertThat(fields.amount().getFirst().value()).isEqualTo(50000L);
        assertThat(json.writeValueAsString(fields))
                .contains("phone_number")
                .doesNotContain("bank", "account_no");
    }
}
