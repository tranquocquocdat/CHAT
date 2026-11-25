package vn.sacompay.chat.message;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.persistence.StoredChatJson;
import vn.sacompay.chat.support.Json;

class StoredChatJsonTest {
    private final Json json = new Json(new ObjectMapper());
    private final StoredChatJson stored = new StoredChatJson(json);

    @Test
    void publicSnapshotsDropInternalAndWrongTaskFields() {
        String source =
                """
            {"role":"SAMI","blocks":[{"type":"topup_draft","draft":{
              "draft_id":"topup","version":2,"status":"PENDING_CONFIRM","task_type":"mobile.topup",
              "_task_type":"mobile.topup","phone_number":"0981234567","provider_name":"Viettel",
              "amount":50000,"fee":0,"total_amount":50000,"missing_fields":[],
              "target_account":"not-a-topup-field","_last_question":"internal"}}]}
            """;
        String output = json.write(stored.message(source));
        assertThat(output)
                .contains("0981234567", "total_amount")
                .doesNotContain("_task_type", "_last_question", "target_account");
    }

    @Test
    void legacyNoticesAndCatalogAreFilteredWithoutChangingTheStoredText() {
        String source =
                """
            {"role":"SAMI","blocks":[
              {"type":"notice","tb_code":"TB-30","content":"retired"},
              {"type":"notice","code":"TB-30","content":"retired"},
              {"type":"notice","code":"TB-26","content":"updated"},
              {"type":"text","content":"TB-30"},
              {"type":"transfer_draft","draft":{"draft_id":"d1","version":2,"amount":null,
                "missing_fields":["amount"],"sources":{"amount":"internal"},"field_states":{},
                "review_ready":false,"is_new_recipient":true,"source_options":[],"action_button":{},
                "_options":[],"bank_options":[]}}]}
            """;
        String output = json.write(stored.message(source));
        assertThat(output)
                .contains("updated", "TB-30", "missing_fields")
                .doesNotContain(
                        "retired",
                        "sources",
                        "field_states",
                        "review_ready",
                        "is_new_recipient",
                        "source_options",
                        "action_button",
                        "_options",
                        "bank_options");
        assertThat(source).contains("retired", "bank_options");
    }
}
