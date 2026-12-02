package vn.sacompay.chat.api;

import org.junit.jupiter.api.Test;
import vn.sacompay.chat.application.*;
import vn.sacompay.chat.api.request.InboundMessage;
import vn.sacompay.chat.persistence.ChatRepository;
import vn.sacompay.chat.validation.MessageValidator;
import static org.assertj.core.api.Assertions.*;

class GeneratedRequestUsageTest {
    @Test
    void generatedEditKeepsTheExistingReplayHashShape() throws Exception {
        var json = new vn.sacompay.chat.support.Json(new tools.jackson.databind.ObjectMapper());
        var request =
                new vn.sacompay.chat.generated.model.EditDraftRequest(
                        "00000000-0000-0000-0000-000000000001",
                        1,
                        new vn.sacompay.chat.generated.model.DraftChanges().amount(500000L));
        String legacy =
                "{\"requestId\":\"00000000-0000-0000-0000-000000000001\",\"version\":1,\"changes\":{\"amount\":500000}}";
        assertThat(json.write(request)).isEqualTo(legacy);
        String expected =
                java.util.HexFormat.of()
                        .formatHex(
                                java.security.MessageDigest.getInstance("SHA-256")
                                        .digest(
                                                ("EDIT_DRAFT/chat/draft\n" + legacy)
                                                        .getBytes(
                                                                java.nio.charset.StandardCharsets
                                                                        .UTF_8)));
        assertThat(LifecycleRequests.hash(json, "EDIT_DRAFT", "chat", "draft", request))
                .isEqualTo(expected);
    }

    @Test
    void servicesConsumeGeneratedRequestsWithoutDuplicateWireDtos() {
        assertThat(InboundMessage.class.getRecordComponents()[0].getType().getPackageName())
                .isEqualTo("vn.sacompay.chat.generated.model");
        for (var type :
                java.util.List.of(
                        ChatRepository.class,
                        DraftEditService.class,
                        TransactionResultService.class,
                        MessageValidator.class))
            for (var method : type.getDeclaredMethods())
                for (var parameter : method.getParameterTypes())
                    if (java.util.Set.of(
                                    "MessageRequest",
                                    "EditDraftRequest",
                                    "UpdateDraftResultRequest",
                                    "DraftChanges")
                            .contains(parameter.getSimpleName()))
                        assertThat(parameter.getPackageName())
                                .isEqualTo("vn.sacompay.chat.generated.model");
    }
}
