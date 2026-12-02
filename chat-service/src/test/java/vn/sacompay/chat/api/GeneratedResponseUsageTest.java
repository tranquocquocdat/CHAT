package vn.sacompay.chat.api;

import org.junit.jupiter.api.Test;
import vn.sacompay.chat.persistence.ChatRepository;
import vn.sacompay.chat.application.*;
import static org.assertj.core.api.Assertions.*;

class GeneratedResponseUsageTest {
    @Test
    void servicesReturnOpenApiResponsesDirectly() {
        for (var type :
                java.util.List.of(
                        ChatRepository.class,
                        ChatService.class,
                        DraftEditService.class,
                        TransactionResultService.class))
            for (var method : type.getDeclaredMethods())
                if (java.util.Set.of("OpenChatResponse", "SendResponse", "HistoryPage")
                        .contains(method.getReturnType().getSimpleName()))
                    assertThat(method.getReturnType().getPackageName())
                            .isEqualTo("vn.sacompay.chat.generated.model");
    }
}
