package io.marketplace.services.chat.draft;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.marketplace.services.chat.client.ai.AiClient;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.entity.ChatMessageEntity;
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
        statistics.clear();
        try {
            SendResponse response =
                    transactionResultRepository.commitResult(
                            chat,
                            "owner",
                            approved,
                            new UpdateDraftResultRequest(
                                            Json.id(),
                                            1,
                                            "tx-read-once",
                                            UpdateDraftResultRequest.StatusEnum.SUCCEEDED)
                                    .completedAt(
                                            java.time.OffsetDateTime.parse(
                                                    "2026-12-02T13:00:00+07:00")),
                            "hash");
            ChatMessage result = response.getMessages().getFirst();
            assertThat(result.getRole()).isEqualTo(RoleEnum.TRANSFER_SYSTEM);
            assertThat(result.getTransaction().getAmount()).isEqualTo(500000L);
            assertThat(result.getTransaction().getCompletedAt().toString())
                    .isEqualTo("2026-12-02T06:00Z");
            assertThat(
                            statistics
                                    .getEntityStatistics(ChatMessageEntity.class.getName())
                                    .getLoadCount())
                    .isZero();
        } finally {
            statistics.setStatisticsEnabled(enabled);
        }
    }

    @Test
    void resultUsesTheVersionExecutedBeforeTheMobileCallback() {
        String id = Json.id(), chat = seed("owner", id);
        edits.edit(
                chat,
                id,
                "owner",
                new EditDraftRequest(Json.id(), 1, new DraftChanges().amount(600000L)));
        SendResponse response =
                results.sync(
                        chat,
                        id,
                        "owner",
                        new UpdateDraftResultRequest(
                                Json.id(),
                                1,
                                "tx-edited",
                                UpdateDraftResultRequest.StatusEnum.SUCCEEDED));
        assertThat(response.getMessages().getFirst().getTransaction().getExecutedVersion())
                .isEqualTo(1);
        assertThat(response.getMessages().getFirst().getTransaction().getAmount())
                .isEqualTo(500000L);
        assertThat(drafts.findById(id).orElseThrow().getVersion()).isEqualTo(3);
    }

    @Test
    void generatedResultPreservesExactReplayWithAnUpstreamTimezoneOffset() {
        String id = Json.id(), chat = seed("owner", id);
        DraftView approved = transactionResultRepository.executedSnapshot(chat, "owner", id, 1);
        UpdateDraftResultRequest request =
                new UpdateDraftResultRequest(
                                Json.id(),
                                1,
                                "official-offset",
                                UpdateDraftResultRequest.StatusEnum.SUCCEEDED)
                        .completedAt(java.time.OffsetDateTime.parse("2026-12-02T13:00:00+07:00"));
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
                new UpdateDraftResultRequest(
                        Json.id(),
                        1,
                        "DEMO-" + Json.id(),
                        UpdateDraftResultRequest.StatusEnum.SUCCEEDED);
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
    }

    @Test
    void resultHttpReturnsAndHistoryRetainsTheSystemRole() throws Exception {
        String id = Json.id(), chat = seed("demo-alice", id);
        UpdateDraftResultRequest request =
                new UpdateDraftResultRequest(
                        Json.id(),
                        1,
                        "DEMO-" + Json.id(),
                        UpdateDraftResultRequest.StatusEnum.SUCCEEDED);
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
    }

    @Test
    void mobileCanReportFailureWithoutAnyTransactionLookup() {
        String id = Json.id(), chat = seed("owner", id);
        SendResponse response =
                results.sync(
                        chat,
                        id,
                        "owner",
                        new UpdateDraftResultRequest(
                                Json.id(),
                                1,
                                "tx-failed",
                                UpdateDraftResultRequest.StatusEnum.FAILED));
        assertThat(response.getMessages().getFirst().getTransaction().getStatus().getValue())
                .isEqualTo("FAILED");
        assertThat(repository.history(chat, "owner", 100, null).getItems()).hasSize(4);
        verifyNoInteractions(ai);
    }

    @Test
    void trustedResultWithDemoPrefixedIdIsPersistedAsTransferSystem() {
        String id = Json.id(), chat = seed("owner", id);
        UpdateDraftResultRequest request =
                new UpdateDraftResultRequest(
                        Json.id(),
                        1,
                        "DEMO-" + Json.id(),
                        UpdateDraftResultRequest.StatusEnum.SUCCEEDED);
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
    }

    @Autowired ChatRepository repository;

    @Autowired ChatTurnRepository chatTurnRepository;

    @Autowired TransactionResultRepository transactionResultRepository;

    @Autowired DraftEditService edits;

    @Autowired TransactionResultService results;

    @MockitoBean AiClient ai;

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
        SendResponse response =
                results.sync(
                        chat,
                        id,
                        "owner",
                        new UpdateDraftResultRequest(
                                Json.id(),
                                1,
                                "tx-late",
                                UpdateDraftResultRequest.StatusEnum.FAILED));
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
        SendResponse response =
                results.sync(
                        chat,
                        id,
                        "owner",
                        new UpdateDraftResultRequest(
                                Json.id(),
                                1,
                                "tx-closed",
                                UpdateDraftResultRequest.StatusEnum.SUCCEEDED));
        assertThat(response.getMessages().getFirst().getDraft()).isNull();
        assertThat(sessions.findById(chat).orElseThrow().getState()).isEqualTo("CLOSED");
    }

    @Test
    void missingStatusAndOtherCustomerCannotUpdateTheDraft() {
        String id = Json.id(), chat = seed("owner", id);
        UpdateDraftResultRequest request =
                new UpdateDraftResultRequest(Json.id(), 1, "tx-mobile-" + Json.id(), null);
        assertThatThrownBy(() -> results.sync(chat, id, "owner", request))
                .isInstanceOf(ApiException.class);
        request.setStatus(UpdateDraftResultRequest.StatusEnum.FAILED);
        assertThatThrownBy(() -> results.sync(chat, id, "other", request))
                .isInstanceOf(ApiException.class);
        assertThat(repository.history(chat, "owner", 100, null).getItems()).hasSize(3);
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
        try (ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<SendResponse> one =
                    workers.submit(
                            () ->
                                    results.sync(
                                            chat,
                                            id,
                                            "owner",
                                            new UpdateDraftResultRequest(
                                                    Json.id(),
                                                    1,
                                                    "tx-concurrent",
                                                    UpdateDraftResultRequest.StatusEnum
                                                            .SUCCEEDED)));
            Future<SendResponse> two =
                    workers.submit(
                            () ->
                                    results.sync(
                                            chat,
                                            id,
                                            "owner",
                                            new UpdateDraftResultRequest(
                                                    Json.id(),
                                                    1,
                                                    "tx-concurrent",
                                                    UpdateDraftResultRequest.StatusEnum
                                                            .SUCCEEDED)));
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
        UpdateDraftResultRequest request =
                new UpdateDraftResultRequest(
                        Json.id(), 1, "tx-final", UpdateDraftResultRequest.StatusEnum.SUCCEEDED);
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
                                new UpdateDraftResultRequest(
                                        Json.id(),
                                        1,
                                        "tx-final",
                                        UpdateDraftResultRequest.StatusEnum.SUCCEEDED)))
                .isEqualTo(response);
        assertThat(repository.history(chat, "owner", 100, null).getItems().getLast())
                .isEqualTo(response.getMessages().getFirst());
        verifyNoInteractions(ai);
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
    void sameRequestIdCannotChangeTheReportedOutcome() {
        String id = Json.id(), chat = seed("owner", id);
        UpdateDraftResultRequest request =
                new UpdateDraftResultRequest(
                        Json.id(),
                        1,
                        "tx-mobile-" + Json.id(),
                        UpdateDraftResultRequest.StatusEnum.SUCCEEDED);
        results.sync(chat, id, "owner", request);
        request.setStatus(UpdateDraftResultRequest.StatusEnum.FAILED);
        assertThatThrownBy(() -> results.sync(chat, id, "owner", request))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        error -> assertThat(error.code).isEqualTo("013.S01.409.01"));
        assertThat(repository.history(chat, "owner", 100, null).getItems()).hasSize(4);
    }

    @Test
    void resultHttpRequiresAValidFinalStatusBeforeAnyWrite() throws Exception {
        String draftId = Json.id(), chatId = seed("demo-alice", draftId);
        for (String tail :
                List.of(
                        "",
                        ",\"status\":null",
                        ",\"status\":\"PENDING\"",
                        ",\"status\":true",
                        ",\"status\":\"SUCCEEDED\",\"completedAt\":\"not-a-date\"")) {
            String body =
                    "{\"requestId\":\""
                            + Json.id()
                            + "\",\"executedVersion\":1,\"transactionId\":\"tx\""
                            + tail
                            + "}";
            mvc.perform(
                            MockMvcRequestBuilders.post(
                                            "/sami/v1/chats/"
                                                    + chatId
                                                    + "/drafts/"
                                                    + draftId
                                                    + "/result")
                                    .header("X-Test-CustomerId", "demo-alice")
                                    .contentType("application/json")
                                    .content(body))
                    .andExpect(MockMvcResultMatchers.status().isBadRequest());
        }
        assertThat(repository.history(chatId, "demo-alice", 100, null).getItems()).hasSize(3);
        assertThat(drafts.findById(draftId).orElseThrow().getVersion()).isEqualTo(1);
        verifyNoInteractions(ai);
    }

    @Test
    void transactionCannotBeAttachedToAnotherChatOrDraft() {
        String firstDraft = Json.id(), firstChat = seed("owner", firstDraft);
        String secondDraft = Json.id(), secondChat = seed("owner", secondDraft);
        String transactionId = "tx-unique-" + Json.id();
        results.sync(
                firstChat,
                firstDraft,
                "owner",
                new UpdateDraftResultRequest(
                        Json.id(),
                        1,
                        transactionId,
                        UpdateDraftResultRequest.StatusEnum.SUCCEEDED));
        assertThatThrownBy(
                        () ->
                                results.sync(
                                        secondChat,
                                        secondDraft,
                                        "owner",
                                        new UpdateDraftResultRequest(
                                                Json.id(),
                                                1,
                                                transactionId,
                                                UpdateDraftResultRequest.StatusEnum.SUCCEEDED)))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        error -> assertThat(error.code).isEqualTo("013.S01.409.08"));
        assertThat(repository.history(secondChat, "owner", 100, null).getItems()).hasSize(3);
        assertThat(drafts.findById(secondDraft).orElseThrow().getVersion()).isEqualTo(1);
    }
}
