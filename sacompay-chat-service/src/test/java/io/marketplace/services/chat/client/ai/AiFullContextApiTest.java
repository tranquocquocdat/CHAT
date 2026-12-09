package io.marketplace.services.chat.client.ai;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.marketplace.services.chat.client.ai.request.UnderstandRequest;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.transaction.TransactionResultClient;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.repository.ChatRepository;
import io.marketplace.services.chat.repository.ChatTurnRepository;
import io.marketplace.services.chat.repository.ChatTurnRepository.StartedTurn;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:ai-full-context;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
        })
@AutoConfigureMockMvc
@ActiveProfiles({"local", "h2"})
class AiFullContextApiTest {
    @MockitoBean AiHttpClient ai;
    @MockitoBean TransactionResultClient transactions;
    @Autowired ChatRepository repository;
    @Autowired ChatTurnRepository chatTurnRepository;
    @Autowired MockMvc mvc;

    @Test
    void fullFlowsFromYamlThroughServiceToAiAndReplayDoesNotCallAiAgain() throws Exception {
        when(ai.understand(any()))
                .thenAnswer(
                        call -> {
                            UnderstandRequest request = call.getArgument(0);
                            return UnderstandResponse.builder()
                                    .schema_version(1)
                                    .request_id(request.requestId())
                                    .intent("unknown")
                                    .relation("other")
                                    .change_type("none")
                                    .language("vi")
                                    .build();
                        });
        String chat = repository.open("demo-alice", "0901234567").getChatId();
        StartedTurn start =
                chatTurnRepository.start(
                        chat,
                        "demo-alice",
                        new MessageRequest(Json.id(), MessageRequest.TypeEnum.TEXT)
                                .text("transfer 100k"),
                        "old-hash");
        TransferDraftState draft =
                TransferDraftState.builder().draftId(Json.id()).amount(100000L).build();
        draft.progress().missingFields(List.of("bank", "account_no"));
        chatTurnRepository.finish(
                chat,
                "demo-alice",
                start,
                ProcessedTurn.builder().draft(draft).text("Which account?").build());
        String body =
                "{\"clientMessageId\":\""
                        + Json.id()
                        + "\",\"type\":\"TEXT\",\"text\":\"double it\"}";
        String path = "/sami/v1/chats/" + chat + "/messages";
        String first =
                mvc.perform(
                                post(path)
                                        .header("X-Test-CustomerId", "demo-alice")
                                        .contentType("application/json")
                                        .content(body))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        String retry =
                mvc.perform(
                                post(path)
                                        .header("X-Test-CustomerId", "demo-alice")
                                        .contentType("application/json")
                                        .content(body))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        assertThat(retry).isEqualTo(first);
        ArgumentCaptor<UnderstandRequest> captor = ArgumentCaptor.forClass(UnderstandRequest.class);
        verify(ai, times(1)).understand(captor.capture());
        UnderstandRequest request = captor.getValue();
        assertThat(request.taskState().fields().amount().value()).isEqualTo(100000L);
        assertThat(request.history().turns()).hasSize(2);
        assertThat(request.history().turns().getFirst().text()).isEqualTo("transfer 100k");
        assertThat(request.history().turns()).noneMatch(t -> "double it".equals(t.text()));
    }
}
