package vn.sacompay.chat.api;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.api.mapper.ApiResponseMapper;
import vn.sacompay.chat.model.Bank;
import vn.sacompay.chat.model.SourceAccount;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.support.MessageRole;
import java.util.List;

class ApiResponseMapperTest {
    private final Json json = new Json(new ObjectMapper());
    private final ApiResponseMapper mapper = new ApiResponseMapper(json);

    @Test
    void generatedResponsesPreserveTheExistingJsonIncludingNullDraftAndMissingFields() {
        var source = new SourceAccount("source-demo", "Demo source");
        var bank = new Bank("970436", "VCB");
        List<DraftView> drafts =
                java.util.Arrays.asList(
                        null,
                        new TransferDraftView(
                                "transfer",
                                1,
                                "PENDING_INPUT",
                                "transfer.domestic",
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                List.of("amount")),
                        new TransferDraftView(
                                "transfer",
                                2,
                                "PENDING_CONFIRM",
                                "transfer.domestic",
                                source,
                                bank,
                                "001234",
                                "DEMO NAME",
                                500000L,
                                "Demo",
                                List.of()),
                        new TopupDraftView(
                                "topup",
                                1,
                                "PENDING_INPUT",
                                "mobile.topup",
                                null,
                                null,
                                null,
                                null,
                                null,
                                0,
                                null,
                                List.of("amount")),
                        new TopupDraftView(
                                "topup",
                                2,
                                "PENDING_CONFIRM",
                                "mobile.topup",
                                "0981234567",
                                "VTT",
                                "Viettel",
                                50000L,
                                source,
                                0,
                                50000L,
                                List.of()));
        for (var draft : drafts) {
            var message =
                    new ChatMessage(
                            "message",
                            1,
                            MessageRole.SAMI,
                            "2026-11-30T00:00:00Z",
                            null,
                            "Demo",
                            null,
                            draft);
            var response = new SendResponse("chat", List.of(message));
            assertThat(json.node(json.write(mapper.send(response))))
                    .isEqualTo(json.node(json.write(response)));
            var history = new HistoryPage(List.of(message), null, false);
            assertThat(json.node(json.write(mapper.history(history))))
                    .isEqualTo(json.node(json.write(history)));
        }
    }

    @Test
    void generatedOpeningPreservesConfigAndGreetingWithoutAddingOptionalNullKeys() {
        var greeting =
                new ChatMessage(
                        "greeting",
                        1,
                        MessageRole.SAMI,
                        "2026-11-30T00:00:00Z",
                        null,
                        "Hello",
                        null,
                        null);
        var response =
                new OpenChatResponse(
                        "chat", List.of(greeting), new OpenChatResponse.Config(true, 2097152, 500));
        var actual = json.node(json.write(mapper.open(response)));
        assertThat(actual).isEqualTo(json.node(json.write(response)));
        assertThat(actual.path("messages").path(0).has("draft")).isTrue();
        assertThat(actual.path("messages").path(0).has("attachment")).isFalse();
    }
}
