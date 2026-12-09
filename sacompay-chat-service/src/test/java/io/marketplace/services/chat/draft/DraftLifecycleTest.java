package io.marketplace.services.chat.draft;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.marketplace.services.chat.client.ai.AiClient;
import io.marketplace.services.chat.client.transaction.TransactionResultClient;
import io.marketplace.services.chat.client.transaction.response.VerifiedTransactionResult;
import io.marketplace.services.chat.client.transaction.response.component.TransactionDetails;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.entity.ChatMessageEntity;
import io.marketplace.services.chat.entity.TaskDraftEntity;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.feature.topup.TopupDraftState;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.mapper.ChatMapper;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.ChatMessage.RoleEnum;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.EditDraftRequest;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.api.TransactionReceipt;
import io.marketplace.services.chat.model.api.UpdateDraftResultRequest;
import io.marketplace.services.chat.repository.ChatRepository;
import io.marketplace.services.chat.repository.ChatSessionJpaRepository;
import io.marketplace.services.chat.repository.ChatTurnRepository;
import io.marketplace.services.chat.repository.ChatTurnRepository.StartedTurn;
import io.marketplace.services.chat.repository.TaskDraftJpaRepository;
import io.marketplace.services.chat.repository.TransactionResultRepository;
import io.marketplace.services.chat.service.DraftEditService;
import io.marketplace.services.chat.service.TransactionResultService;
import io.marketplace.services.chat.utils.Json;

import jakarta.persistence.EntityManagerFactory;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:lifecycle;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
            "chat.fixture-dataset=legacy"
        })
@ActiveProfiles({"local", "h2"})
@AutoConfigureMockMvc
class DraftLifecycleTest {
    @Test
    void resultCommitDoesNotReloadHistoricalMessages() {
        String id = Json.id(), chat = seed("owner", id);
        DraftView approved = transactionResultRepository.executedSnapshot(chat, "owner", id, 1);
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean enabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        when(lookup.lookup(TaskType.TRANSFER, "tx-read-once"))
                .thenAnswer(
                        invocation -> {
                            assertThat(
                                            TransactionSynchronizationManager
                                                    .isActualTransactionActive())
                                    .isFalse();
                            statistics.clear();
                            return new VerifiedTransactionResult(
                                    "owner",
                                    "tx-read-once",
                                    TransactionDetails.from(approved),
                                    "SUCCEEDED",
                                    "2026-12-02T13:00:00+07:00");
                        });
        try {
            SendResponse response =
                    results.sync(
                            chat,
                            id,
                            "owner",
                            new UpdateDraftResultRequest(Json.id(), 1, "tx-read-once"));
            ChatMessage result = response.getMessages().getFirst();
            assertThat(result.getRole()).isEqualTo(RoleEnum.TRANSFER_SYSTEM);
            assertThat(result.getTransaction().getAmount()).isEqualTo(500000L);
            assertThat(result.getTransaction().getCompletedAt().toString())
                    .isEqualTo("2026-12-02T06:00Z");
            assertThat(
                            statistics
                                    .getEntityStatistics(ChatMessageEntity.class.getName())
                                    .getLoadCount())
                    .as("historical message loads after the external result lookup")
                    .isZero();
        } finally {
            statistics.setStatisticsEnabled(enabled);
        }
    }

    @Test
    void resultUsesTheExecutedVersionWhenTheDraftIsEditedDuringLookup() {
        String id = Json.id(), chat = seed("owner", id);
        DraftView approved = transactionResultRepository.executedSnapshot(chat, "owner", id, 1);
        when(lookup.lookup(TaskType.TRANSFER, "tx-edited-during-lookup"))
                .thenAnswer(
                        invocation -> {
                            edits.edit(
                                    chat,
                                    id,
                                    "owner",
                                    new EditDraftRequest(
                                            Json.id(), 1, new DraftChanges().amount(600000L)));
                            return new VerifiedTransactionResult(
                                    "owner",
                                    "tx-edited-during-lookup",
                                    TransactionDetails.from(approved),
                                    "SUCCEEDED",
                                    null);
                        });

        SendResponse response =
                results.sync(
                        chat,
                        id,
                        "owner",
                        new UpdateDraftResultRequest(Json.id(), 1, "tx-edited-during-lookup"));
        TransactionReceipt receipt = response.getMessages().getFirst().getTransaction();
        assertThat(receipt.getExecutedVersion()).isEqualTo(1);
        assertThat(receipt.getAmount()).isEqualTo(500000L);
        TaskDraftEntity saved = drafts.findById(id).orElseThrow();
        assertThat(saved.getVersion()).isEqualTo(3);
        assertThat(json.node(saved.getBodyJson()).path("amount").asLong()).isEqualTo(500000L);
        assertThat(json.node(saved.getBodyJson()).path("status").asString()).isEqualTo("SUCCEEDED");
    }

    @Test
    void generatedResultPreservesExactReplayWithAnUpstreamTimezoneOffset() {
        String id = Json.id(), chat = seed("owner", id);
        DraftView approved = transactionResultRepository.executedSnapshot(chat, "owner", id, 1);
        when(lookup.lookup(any(), any()))
                .thenReturn(
                        new VerifiedTransactionResult(
                                "owner",
                                "official-offset",
                                TransactionDetails.from(approved),
                                "SUCCEEDED",
                                "2026-12-02T13:00:00+07:00"));
        UpdateDraftResultRequest request =
                new UpdateDraftResultRequest(Json.id(), 1, "official-offset");
        SendResponse response = results.sync(chat, id, "owner", request);
        assertThat(json.node(json.write(results.sync(chat, id, "owner", request))))
                .isEqualTo(json.node(json.write(response)));
        assertThat(repository.history(chat, "owner", 100, null).getItems().getLast())
                .isEqualTo(response.getMessages().getFirst());
    }

    @Test
    void topupResultHasItsOwnSystemRoleAndSurvivesHistoryAndRetry() {
        String id = Json.id(), chat = repository.open("owner", "0901234567").getChatId();
        StartedTurn start =
                chatTurnRepository.start(
                        chat,
                        "owner",
                        new MessageRequest(Json.id(), MessageRequest.TypeEnum.TEXT)
                                .text("topup")
                                .language(null)
                                .image(null),
                        Json.id());
        TopupDraftState draft =
                TopupDraftState.builder()
                        .draftId(id)
                        .phoneNumber("0981234567")
                        .providerCode("VIETTEL")
                        .amount(100000L)
                        .totalAmount(100000L)
                        .status("PENDING_CONFIRM")
                        .build();
        chatTurnRepository.finish(
                chat, "owner", start, ProcessedTurn.builder().draft(draft).text("Review").build());
        UpdateDraftResultRequest request =
                new UpdateDraftResultRequest(Json.id(), 1, "DEMO-" + Json.id());
        verifiedResult(chat, id, "owner", request.getTransactionId());
        SendResponse response = results.sync(chat, id, "owner", request);
        ChatMessage message = response.getMessages().getFirst();
        assertThat(message.getRole().name()).isEqualTo("TOPUP_SYSTEM");
        assertThat(message.getTransaction().getTaskType().getValue()).isEqualTo("mobile.topup");
        assertThat(message.getTransaction().getStatus().getValue()).isEqualTo("SUCCEEDED");
        assertThat(message.getDraft()).isNull();
        assertThat(results.sync(chat, id, "owner", request)).isEqualTo(response);
        assertThat(repository.history(chat, "owner", 100, null).getItems().getLast())
                .isEqualTo(message);
        verifyNoInteractions(ai);
        verify(lookup).lookup(TaskType.TOPUP, request.getTransactionId());
    }

    @Test
    void resultHttpReturnsAndHistoryRetainsTheSystemRole() throws Exception {
        String id = Json.id(), chat = seed("demo-alice", id);
        UpdateDraftResultRequest request =
                new UpdateDraftResultRequest(Json.id(), 1, "DEMO-" + Json.id());
        verifiedResult(chat, id, "demo-alice", request.getTransactionId());
        mvc.perform(
                        MockMvcRequestBuilders.post(
                                        "/sami/v1/chats/" + chat + "/drafts/" + id + "/result")
                                .header("X-Test-CustomerId", "demo-alice")
                                .contentType("application/json")
                                .content(json.write(request)))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(
                        MockMvcResultMatchers.jsonPath("messages[0].role").value("TRANSFER_SYSTEM"))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("messages[0].transaction.simulated")
                                .doesNotExist());
        mvc.perform(
                        MockMvcRequestBuilders.get("/sami/v1/chats/" + chat + "/messages?limit=1")
                                .header("X-Test-CustomerId", "demo-alice"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(
                        MockMvcResultMatchers.jsonPath("items[0].role").value("TRANSFER_SYSTEM"));
        verifyNoInteractions(ai);
        verify(lookup).lookup(TaskType.TRANSFER, request.getTransactionId());
    }

    @Test
    void demoIdsNeverBypassUnavailableTrustedLookup() {
        String id = Json.id(), chat = seed("owner", id);
        when(lookup.lookup(any(), any()))
                .thenThrow(new ApiException(503, "013.S01.503.03", "Unavailable", true));
        assertThatThrownBy(
                        () ->
                                results.sync(
                                        chat,
                                        id,
                                        "owner",
                                        new UpdateDraftResultRequest(
                                                Json.id(), 1, "DEMO-" + Json.id())))
                .isInstanceOfSatisfying(
                        ApiException.class, e -> assertThat(e.code).isEqualTo("013.S01.503.03"));
        assertThat(repository.history(chat, "owner", 100, null).getItems()).hasSize(3);
        assertThat(drafts.findById(id).orElseThrow().getVersion()).isEqualTo(1);
        verify(lookup).lookup(eq(TaskType.TRANSFER), startsWith("DEMO-"));
    }

    @Test
    void trustedResultWithDemoPrefixedIdIsPersistedAsTransferSystem() {
        String id = Json.id(), chat = seed("owner", id);
        UpdateDraftResultRequest request =
                new UpdateDraftResultRequest(Json.id(), 1, "DEMO-" + Json.id());
        verifiedResult(chat, id, "owner", request.getTransactionId());
        SendResponse response = results.sync(chat, id, "owner", request);
        assertThat(response.getMessages().getFirst().getRole().name()).isEqualTo("TRANSFER_SYSTEM");
        assertThat(
                        json.node(json.write(response))
                                .path("messages")
                                .get(0)
                                .path("transaction")
                                .has("simulated"))
                .isFalse();
        assertThat(repository.history(chat, "owner", 100, null).getItems().getLast())
                .isEqualTo(response.getMessages().getFirst());
        assertThat(results.sync(chat, id, "owner", request)).isEqualTo(response);
        verifyNoInteractions(ai);
        verify(lookup).lookup(TaskType.TRANSFER, request.getTransactionId());
    }

    @Autowired ChatRepository repository;
    @Autowired ChatTurnRepository chatTurnRepository;
    @Autowired TransactionResultRepository transactionResultRepository;
    @Autowired DraftEditService edits;
    @Autowired TransactionResultService results;
    @MockitoBean AiClient ai;
    @MockitoBean TransactionResultClient lookup;
    @Autowired MockMvc mvc;
    @Autowired Json json;
    @Autowired TaskDraftJpaRepository drafts;
    @Autowired ChatSessionJpaRepository sessions;
    @Autowired EntityManagerFactory entityManagerFactory;

    @Test
    void generatedConstraintsRejectInvalidDraftValuesBeforeAnyUpdate() throws Exception {
        String id = Json.id(), chat = seed("demo-alice", id);
        for (DraftChanges changes :
                List.of(
                        new DraftChanges().amount(0L),
                        new DraftChanges().amount(1000000000000L),
                        new DraftChanges().accountNo("abc"),
                        new DraftChanges().bankCode("a".repeat(129)),
                        new DraftChanges().reference("a".repeat(191)),
                        new DraftChanges().sourceAccountRef("a".repeat(129)),
                        new DraftChanges().phoneNumber("1".repeat(129)))) {
            mvc.perform(
                            MockMvcRequestBuilders.patch("/sami/v1/chats/" + chat + "/drafts/" + id)
                                    .header("X-Test-CustomerId", "demo-alice")
                                    .contentType("application/json")
                                    .content(
                                            json.write(
                                                    new EditDraftRequest(Json.id(), 1, changes))))
                    .andExpect(MockMvcResultMatchers.status().isBadRequest())
                    .andExpect(
                            MockMvcResultMatchers.jsonPath("errors[0].code")
                                    .value("013.S01.400.07"));
        }
        assertThat(drafts.findById(id).orElseThrow().getVersion()).isEqualTo(1);
        verifyNoInteractions(ai);
    }

    @Test
    void patchHttpContractIsStrictAndReturnsOnlySami() throws Exception {
        String id = Json.id(), chat = seed("demo-alice", id);
        EditDraftRequest request =
                new EditDraftRequest(
                        Json.id(),
                        1,
                        new DraftChanges()
                                .bankCode(null)
                                .accountNo(null)
                                .amount(600000L)
                                .reference(null)
                                .sourceAccountRef(null)
                                .phoneNumber(null));
        String url = "/sami/v1/chats/" + chat + "/drafts/" + id;
        mvc.perform(
                        MockMvcRequestBuilders.patch(url)
                                .header("X-Test-CustomerId", "demo-alice")
                                .contentType("application/json")
                                .content(json.write(request)))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("messages.length()").value(1))
                .andExpect(MockMvcResultMatchers.jsonPath("messages[0].role").value("SAMI"));
        for (String invalid :
                List.of(
                        "{\"requestId\":\""
                                + Json.id()
                                + "\",\"version\":2,\"changes\":{\"amount\":\"500\"}}",
                        "{\"requestId\":\""
                                + Json.id()
                                + "\",\"version\":2,\"changes\":{\"amount\":null}}",
                        "{\"requestId\":\""
                                + Json.id()
                                + "\",\"version\":2,\"changes\":{\"providerCode\":\"OTHER\"}}")) {
            mvc.perform(
                            MockMvcRequestBuilders.patch(url)
                                    .header("X-Test-CustomerId", "demo-alice")
                                    .contentType("application/json")
                                    .content(invalid))
                    .andExpect(MockMvcResultMatchers.status().isBadRequest());
        }
        verifyNoInteractions(ai);
    }

    @Test
    void lateResultUsesApprovedVersionAndPreservesNewerActiveDraft() {
        String id = Json.id(), chat = seed("owner", id);
        DraftView approved = transactionResultRepository.executedSnapshot(chat, "owner", id, 1);
        String next = Json.id();
        StartedTurn start =
                chatTurnRepository.start(
                        chat,
                        "owner",
                        new MessageRequest(Json.id(), MessageRequest.TypeEnum.TEXT)
                                .text("next")
                                .language(null)
                                .image(null),
                        Json.id());
        chatTurnRepository.finish(
                chat,
                "owner",
                start,
                ProcessedTurn.builder()
                        .draft(TransferDraftState.builder().draftId(next).amount(900000L).build())
                        .text("Next")
                        .closeDraft(true)
                        .build());
        when(lookup.lookup(any(), any()))
                .thenReturn(
                        new VerifiedTransactionResult(
                                "owner",
                                "tx-late",
                                TransactionDetails.from(approved),
                                "FAILED",
                                null));
        SendResponse response =
                results.sync(
                        chat, id, "owner", new UpdateDraftResultRequest(Json.id(), 1, "tx-late"));
        assertThat(response.getMessages().getFirst().getTransaction().getDraftId()).isEqualTo(id);
        assertThat(ChatMapper.draftId(response.getMessages().getFirst().getDraft()))
                .isEqualTo(next);
        assertThat(sessions.findById(chat).orElseThrow().getCurrentDraftId()).isEqualTo(next);
        assertThat(
                        json.node(drafts.findById(id).orElseThrow().getBodyJson())
                                .path("status")
                                .asString())
                .isEqualTo("FAILED");
    }

    @Test
    void verifiedCallbackCanCompleteAClosedSessionWithoutReopeningIt() {
        String id = Json.id(), chat = seed("owner", id);
        DraftView approved = transactionResultRepository.executedSnapshot(chat, "owner", id, 1);
        repository.close(chat, "owner");
        when(lookup.lookup(any(), any()))
                .thenReturn(
                        new VerifiedTransactionResult(
                                "owner",
                                "tx-closed",
                                TransactionDetails.from(approved),
                                "SUCCEEDED",
                                null));
        SendResponse response =
                results.sync(
                        chat, id, "owner", new UpdateDraftResultRequest(Json.id(), 1, "tx-closed"));
        assertThat(response.getMessages().getFirst().getDraft()).isNull();
        assertThat(sessions.findById(chat).orElseThrow().getState()).isEqualTo("CLOSED");
    }

    @Test
    void nonfinalOrMismatchedResultsWriteNothingAndRemainRetryable() {
        String id = Json.id(), chat = seed("owner", id);
        DraftView approved = transactionResultRepository.executedSnapshot(chat, "owner", id, 1);
        UpdateDraftResultRequest request = new UpdateDraftResultRequest(Json.id(), 1, "tx-pending");
        when(lookup.lookup(any(), any()))
                .thenReturn(
                        new VerifiedTransactionResult(
                                "owner",
                                "tx-pending",
                                TransactionDetails.from(approved),
                                "PENDING",
                                null));
        assertThatThrownBy(() -> results.sync(chat, id, "owner", request))
                .isInstanceOfSatisfying(
                        ApiException.class, e -> assertThat(e.code).isEqualTo("013.S01.409.06"));
        assertThat(repository.history(chat, "owner", 100, null).getItems()).hasSize(3);
        when(lookup.lookup(any(), any()))
                .thenReturn(
                        new VerifiedTransactionResult(
                                "other",
                                "tx-pending",
                                TransactionDetails.from(approved),
                                "SUCCEEDED",
                                null));
        assertThatThrownBy(() -> results.sync(chat, id, "owner", request))
                .isInstanceOfSatisfying(
                        ApiException.class, e -> assertThat(e.code).isEqualTo("013.S01.409.07"));
        assertThat(repository.history(chat, "owner", 100, null).getItems()).hasSize(3);
        when(lookup.lookup(any(), any()))
                .thenReturn(
                        new VerifiedTransactionResult(
                                "owner",
                                "tx-pending",
                                TransactionDetails.from(approved),
                                "FAILED",
                                null));
        assertThat(
                        results.sync(chat, id, "owner", request)
                                .getMessages()
                                .getFirst()
                                .getTransaction()
                                .getStatus()
                                .getValue())
                .isEqualTo("FAILED");
    }

    @Test
    void concurrentCallbacksCreateExactlyOneResultMessage() throws Exception {
        String id = Json.id(), chat = seed("owner", id);
        DraftView approved = transactionResultRepository.executedSnapshot(chat, "owner", id, 1);
        when(lookup.lookup(any(), any()))
                .thenReturn(
                        new VerifiedTransactionResult(
                                "owner",
                                "tx-concurrent",
                                TransactionDetails.from(approved),
                                "SUCCEEDED",
                                null));
        try (ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<SendResponse> one =
                    workers.submit(
                            () ->
                                    results.sync(
                                            chat,
                                            id,
                                            "owner",
                                            new UpdateDraftResultRequest(
                                                    Json.id(), 1, "tx-concurrent")));
            Future<SendResponse> two =
                    workers.submit(
                            () ->
                                    results.sync(
                                            chat,
                                            id,
                                            "owner",
                                            new UpdateDraftResultRequest(
                                                    Json.id(), 1, "tx-concurrent")));
            assertThat(one.get()).isEqualTo(two.get());
        }
        assertThat(repository.history(chat, "owner", 100, null).getItems()).hasSize(4);
        assertThat(drafts.findById(id).orElseThrow().getVersion()).isEqualTo(2);
    }

    @Test
    void messageRejectsActionAndActionPropertyWithoutAi() throws Exception {
        String id = Json.id(), chat = seed("demo-alice", id);
        for (String type : List.of("ACTION", "TEXT")) {
            String body =
                    json.write(
                            Map.of(
                                    "clientMessageId",
                                    Json.id(),
                                    "type",
                                    type,
                                    "action",
                                    Map.of(
                                            "draftId",
                                            id,
                                            "version",
                                            1,
                                            "changes",
                                            Map.of("amount", 600000))));
            mvc.perform(
                            MockMvcRequestBuilders.post("/sami/v1/chats/" + chat + "/messages")
                                    .header("X-Test-CustomerId", "demo-alice")
                                    .contentType("application/json")
                                    .content(body))
                    .andExpect(MockMvcResultMatchers.status().isBadRequest());
        }
        verifyNoInteractions(ai);
    }

    @Test
    void verifiedResultIsFinalReplayedAndVisibleInHistory() {
        String id = Json.id(), chat = seed("owner", id);
        DraftView approved = transactionResultRepository.executedSnapshot(chat, "owner", id, 1);
        when(lookup.lookup(any(), any()))
                .thenReturn(
                        new VerifiedTransactionResult(
                                "owner",
                                "tx-final",
                                TransactionDetails.from(approved),
                                "SUCCEEDED",
                                null));
        UpdateDraftResultRequest request = new UpdateDraftResultRequest(Json.id(), 1, "tx-final");
        SendResponse response = results.sync(chat, id, "owner", request);
        assertThat(response.getMessages()).hasSize(1);
        assertThat(response.getMessages().getFirst().getDraft()).isNull();
        assertThat(response.getMessages().getFirst().getTransaction().getStatus().getValue())
                .isEqualTo("SUCCEEDED");
        assertThat(results.sync(chat, id, "owner", request)).isEqualTo(response);
        assertThat(
                        results.sync(
                                chat,
                                id,
                                "owner",
                                new UpdateDraftResultRequest(Json.id(), 1, "tx-final")))
                .isEqualTo(response);
        assertThat(repository.history(chat, "owner", 100, null).getItems().getLast())
                .isEqualTo(response.getMessages().getFirst());
        verifyNoInteractions(ai);
    }

    private void verifiedResult(String chat, String draft, String owner, String transactionId) {
        DraftView approved = transactionResultRepository.executedSnapshot(chat, owner, draft, 1);
        when(lookup.lookup(any(), eq(transactionId)))
                .thenReturn(
                        new VerifiedTransactionResult(
                                owner,
                                transactionId,
                                TransactionDetails.from(approved),
                                "SUCCEEDED",
                                "2026-12-02T06:00:00Z"));
    }

    private String seed(String owner, String id) {
        String chat = repository.open(owner, "0901234567").getChatId();
        StartedTurn start =
                chatTurnRepository.start(
                        chat,
                        owner,
                        new MessageRequest(Json.id(), MessageRequest.TypeEnum.TEXT)
                                .text("transfer")
                                .language(null)
                                .image(null),
                        Json.id());
        TransferDraftState draft =
                TransferDraftState.builder()
                        .draftId(id)
                        .amount(500000L)
                        .status("PENDING_CONFIRM")
                        .build();
        chatTurnRepository.finish(
                chat, owner, start, ProcessedTurn.builder().draft(draft).text("Review").build());
        return chat;
    }

    @Test
    void editCreatesOnlySamiAndReplaysBeforeCheckingVersion() {
        String id = Json.id(), chat = seed("demo-alice", id);
        EditDraftRequest request =
                new EditDraftRequest(
                        Json.id(),
                        1,
                        new DraftChanges()
                                .bankCode(null)
                                .accountNo(null)
                                .amount(600000L)
                                .reference(null)
                                .sourceAccountRef(null)
                                .phoneNumber(null));
        SendResponse response = edits.edit(chat, id, "demo-alice", request);
        assertThat(response.getMessages()).hasSize(1);
        assertThat(response.getMessages().getFirst().getRole()).isEqualTo(RoleEnum.SAMI);
        assertThat(ChatMapper.version(response.getMessages().getFirst().getDraft())).isEqualTo(2);
        assertThat(edits.edit(chat, id, "demo-alice", request)).isEqualTo(response);
        assertThatThrownBy(() -> edits.edit(chat, id, "other", request))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(
                        () ->
                                edits.edit(
                                        chat,
                                        id,
                                        "demo-alice",
                                        new EditDraftRequest(Json.id(), 1, request.getChanges())))
                .isInstanceOf(ApiException.class);
        assertThat(repository.history(chat, "demo-alice", 100, null).getItems()).hasSize(4);
        verifyNoInteractions(ai);
    }

    @Test
    void unavailableLookupDoesNotCreateAReceiptOrChangeTheDraft() {
        String id = Json.id(), chat = seed("owner", id);
        when(lookup.lookup(any(), any()))
                .thenThrow(new ApiException(503, "013.S01.503.03", "Unavailable", true));
        assertThatThrownBy(
                        () ->
                                results.sync(
                                        chat,
                                        id,
                                        "owner",
                                        new UpdateDraftResultRequest(Json.id(), 1, "tx-1")))
                .isInstanceOf(ApiException.class);
        assertThat(repository.history(chat, "owner", 100, null).getItems()).hasSize(3);
        verifyNoInteractions(ai);
    }
}
