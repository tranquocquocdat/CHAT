package vn.sacompay.chat.draft;

import vn.sacompay.chat.api.ChatResponses;
import vn.sacompay.chat.generated.model.ChatMessage.RoleEnum;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.generated.model.MessageRequest;
import vn.sacompay.chat.generated.model.DraftChanges;
import vn.sacompay.chat.generated.model.EditDraftRequest;
import vn.sacompay.chat.generated.model.UpdateDraftResultRequest;
import vn.sacompay.chat.api.request.*;
import vn.sacompay.chat.application.*;
import vn.sacompay.chat.persistence.ChatRepository;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.transfer.TransferDraft;
import vn.sacompay.chat.transaction.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:lifecycle;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
            "chat.fixture-dataset=legacy",
            "chat.transaction.demo-enabled=true"
        })
@ActiveProfiles("local")
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class DraftLifecycleTest {
    @Test
    void generatedResultPreservesExactReplayWithAnUpstreamTimezoneOffset() {
        String id = Json.id(), chat = seed("owner", id);
        var approved = repository.executedSnapshot(chat, "owner", id, 1);
        when(lookup.lookup(any(), any()))
                .thenReturn(
                        new VerifiedTransactionResult(
                                "owner",
                                "official-offset",
                                TransactionDetails.from(approved),
                                "SUCCEEDED",
                                "2026-12-02T13:00:00+07:00"));
        var request = new UpdateDraftResultRequest(Json.id(), 1, "official-offset");
        var response = results.sync(chat, id, "owner", request);
        assertThat(json.node(json.write(results.sync(chat, id, "owner", request))))
                .isEqualTo(json.node(json.write(response)));
        assertThat(repository.history(chat, "owner", 100, null).getItems().getLast())
                .isEqualTo(response.getMessages().getFirst());
    }

    @Test
    void topupResultHasItsOwnSystemRoleAndSurvivesHistoryAndRetry() {
        String id = Json.id(), chat = repository.open("owner").getChatId();
        var start =
                repository.start(
                        chat,
                        "owner",
                        new MessageRequest(Json.id(), MessageRequest.TypeEnum.TEXT)
                                .text("topup")
                                .language(null)
                                .image(null),
                        Json.id());
        var draft =
                vn.sacompay.chat.topup.MobileTopupDraft.builder()
                        .draftId(id)
                        .phoneNumber("0981234567")
                        .providerCode("VIETTEL")
                        .amount(100000L)
                        .totalAmount(100000L)
                        .status("PENDING_CONFIRM")
                        .build();
        repository.finish(chat, "owner", start, new ProcessedTurn(draft, "Review"));
        var request = new UpdateDraftResultRequest(Json.id(), 1, "DEMO-" + Json.id());
        var response = results.sync(chat, id, "owner", request);
        var message = response.getMessages().getFirst();
        assertThat(message.getRole().name()).isEqualTo("TOPUP_SYSTEM");
        assertThat(message.getTransaction().getTaskType().getValue()).isEqualTo("mobile.topup");
        assertThat(message.getTransaction().getStatus().getValue()).isEqualTo("SUCCEEDED");
        assertThat(message.getDraft()).isNull();
        assertThat(results.sync(chat, id, "owner", request)).isEqualTo(response);
        assertThat(repository.history(chat, "owner", 100, null).getItems().getLast())
                .isEqualTo(message);
        verifyNoInteractions(ai, lookup);
    }

    @Test
    void resultHttpReturnsAndHistoryRetainsTheSystemRole() throws Exception {
        String id = Json.id(), chat = seed("demo-alice", id);
        var request = new UpdateDraftResultRequest(Json.id(), 1, "DEMO-" + Json.id());
        mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        "/sami/v1/chats/" + chat + "/drafts/" + id + "/result")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(json.write(request)))
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                                .isOk())
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                        "messages[0].role")
                                .value("TRANSFER_SYSTEM"))
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                        "messages[0].transaction.simulated")
                                .value(true));
        mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                                        "/sami/v1/chats/" + chat + "/messages?limit=1")
                                .header("Authorization", "Bearer demo-alice"))
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                                .isOk())
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                        "items[0].role")
                                .value("TRANSFER_SYSTEM"));
        verifyNoInteractions(ai, lookup);
    }

    @Test
    void demoIdsDoNotBypassLookupWhenSimulationIsDisabled() {
        org.springframework.test.util.ReflectionTestUtils.setField(results, "demoEnabled", false);
        try {
            String id = Json.id(), chat = seed("owner", id);
            when(lookup.lookup(any(), any()))
                    .thenThrow(
                            new ApiException(
                                    503, "RESULT_LOOKUP_UNAVAILABLE", "Unavailable", true));
            assertThatThrownBy(
                            () ->
                                    results.sync(
                                            chat,
                                            id,
                                            "owner",
                                            new UpdateDraftResultRequest(
                                                    Json.id(), 1, "DEMO-" + Json.id())))
                    .isInstanceOfSatisfying(
                            ApiException.class,
                            e -> assertThat(e.code).isEqualTo("RESULT_LOOKUP_UNAVAILABLE"));
            assertThat(repository.history(chat, "owner", 100, null).getItems()).hasSize(3);
        } finally {
            org.springframework.test.util.ReflectionTestUtils.setField(
                    results, "demoEnabled", true);
        }
    }

    @Test
    void localDemoResultIsPersistedAsTransferSystem() {
        String id = Json.id(), chat = seed("owner", id);
        var request = new UpdateDraftResultRequest(Json.id(), 1, "DEMO-" + Json.id());
        var response = results.sync(chat, id, "owner", request);
        assertThat(response.getMessages().getFirst().getRole().name()).isEqualTo("TRANSFER_SYSTEM");
        assertThat(response.getMessages().getFirst().getTransaction().getSimulated()).isTrue();
        assertThat(repository.history(chat, "owner", 100, null).getItems().getLast())
                .isEqualTo(response.getMessages().getFirst());
        assertThat(results.sync(chat, id, "owner", request)).isEqualTo(response);
        verifyNoInteractions(ai, lookup);
    }

    @Autowired ChatRepository repository;
    @Autowired DraftEditService edits;
    @Autowired TransactionResultService results;
    @MockitoBean AiClient ai;
    @MockitoBean TransactionResultClient lookup;
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
    @Autowired Json json;
    @Autowired vn.sacompay.chat.persistence.TaskDraftJpaRepository drafts;
    @Autowired vn.sacompay.chat.persistence.ChatSessionJpaRepository sessions;

    @Test
    void patchHttpContractIsStrictAndReturnsOnlySami() throws Exception {
        String id = Json.id(), chat = seed("demo-alice", id);
        var request =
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
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                                        url)
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(json.write(request)))
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                                .isOk())
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                        "messages.length()")
                                .value(1))
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                        "messages[0].role")
                                .value("SAMI"));
        for (String invalid :
                java.util.List.of(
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
                            org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                    .patch(url)
                                    .header("Authorization", "Bearer demo-alice")
                                    .contentType("application/json")
                                    .content(invalid))
                    .andExpect(
                            org.springframework.test.web.servlet.result.MockMvcResultMatchers
                                    .status()
                                    .isBadRequest());
        }
        verifyNoInteractions(ai);
    }

    @Test
    void lateResultUsesApprovedVersionAndPreservesNewerActiveDraft() {
        String id = Json.id(), chat = seed("owner", id);
        var approved = repository.executedSnapshot(chat, "owner", id, 1);
        String next = Json.id();
        var start =
                repository.start(
                        chat,
                        "owner",
                        new MessageRequest(Json.id(), MessageRequest.TypeEnum.TEXT)
                                .text("next")
                                .language(null)
                                .image(null),
                        Json.id());
        repository.finish(
                chat,
                "owner",
                start,
                new ProcessedTurn(
                        TransferDraft.builder().draftId(next).amount(900000L).build(),
                        "Next",
                        true));
        when(lookup.lookup(any(), any()))
                .thenReturn(
                        new VerifiedTransactionResult(
                                "owner",
                                "tx-late",
                                TransactionDetails.from(approved),
                                "FAILED",
                                null));
        var response =
                results.sync(
                        chat, id, "owner", new UpdateDraftResultRequest(Json.id(), 1, "tx-late"));
        assertThat(response.getMessages().getFirst().getTransaction().getDraftId()).isEqualTo(id);
        assertThat(ChatResponses.draftId(response.getMessages().getFirst().getDraft()))
                .isEqualTo(next);
        assertThat(sessions.findById(chat).orElseThrow().getCurrentDraftId()).isEqualTo(next);
        assertThat(
                        json.node(drafts.findById(id).orElseThrow().getBodyJson())
                                .path("status")
                                .asText())
                .isEqualTo("FAILED");
    }

    @Test
    void verifiedCallbackCanCompleteAClosedSessionWithoutReopeningIt() {
        String id = Json.id(), chat = seed("owner", id);
        var approved = repository.executedSnapshot(chat, "owner", id, 1);
        repository.close(chat, "owner");
        when(lookup.lookup(any(), any()))
                .thenReturn(
                        new VerifiedTransactionResult(
                                "owner",
                                "tx-closed",
                                TransactionDetails.from(approved),
                                "SUCCEEDED",
                                null));
        var response =
                results.sync(
                        chat, id, "owner", new UpdateDraftResultRequest(Json.id(), 1, "tx-closed"));
        assertThat(response.getMessages().getFirst().getDraft()).isNull();
        assertThat(sessions.findById(chat).orElseThrow().getState()).isEqualTo("CLOSED");
    }

    @Test
    void nonfinalOrMismatchedResultsWriteNothingAndRemainRetryable() {
        String id = Json.id(), chat = seed("owner", id);
        var approved = repository.executedSnapshot(chat, "owner", id, 1);
        var request = new UpdateDraftResultRequest(Json.id(), 1, "tx-pending");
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
                        ApiException.class,
                        e -> assertThat(e.code).isEqualTo("TRANSACTION_NOT_FINAL"));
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
                        ApiException.class,
                        e -> assertThat(e.code).isEqualTo("TRANSACTION_MISMATCH"));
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
        var approved = repository.executedSnapshot(chat, "owner", id, 1);
        when(lookup.lookup(any(), any()))
                .thenReturn(
                        new VerifiedTransactionResult(
                                "owner",
                                "tx-concurrent",
                                TransactionDetails.from(approved),
                                "SUCCEEDED",
                                null));
        try (var workers = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            var one =
                    workers.submit(
                            () ->
                                    results.sync(
                                            chat,
                                            id,
                                            "owner",
                                            new UpdateDraftResultRequest(
                                                    Json.id(), 1, "tx-concurrent")));
            var two =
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
        for (String type : java.util.List.of("ACTION", "TEXT")) {
            String body =
                    json.write(
                            java.util.Map.of(
                                    "clientMessageId",
                                    Json.id(),
                                    "type",
                                    type,
                                    "action",
                                    java.util.Map.of(
                                            "draftId",
                                            id,
                                            "version",
                                            1,
                                            "changes",
                                            java.util.Map.of("amount", 600000))));
            mvc.perform(
                            org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                    .post("/sami/v1/chats/" + chat + "/messages")
                                    .header("Authorization", "Bearer demo-alice")
                                    .contentType("application/json")
                                    .content(body))
                    .andExpect(
                            org.springframework.test.web.servlet.result.MockMvcResultMatchers
                                    .status()
                                    .isBadRequest());
        }
        verifyNoInteractions(ai);
    }

    @Test
    void verifiedResultIsFinalReplayedAndVisibleInHistory() {
        String id = Json.id(), chat = seed("owner", id);
        var approved = repository.executedSnapshot(chat, "owner", id, 1);
        when(lookup.lookup(any(), any()))
                .thenReturn(
                        new VerifiedTransactionResult(
                                "owner",
                                "tx-final",
                                TransactionDetails.from(approved),
                                "SUCCEEDED",
                                null));
        var request = new UpdateDraftResultRequest(Json.id(), 1, "tx-final");
        var response = results.sync(chat, id, "owner", request);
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

    private String seed(String owner, String id) {
        String chat = repository.open(owner).getChatId();
        var start =
                repository.start(
                        chat,
                        owner,
                        new MessageRequest(Json.id(), MessageRequest.TypeEnum.TEXT)
                                .text("transfer")
                                .language(null)
                                .image(null),
                        Json.id());
        var draft =
                TransferDraft.builder()
                        .draftId(id)
                        .amount(500000L)
                        .status("PENDING_CONFIRM")
                        .build();
        repository.finish(chat, owner, start, new ProcessedTurn(draft, "Review"));
        return chat;
    }

    @Test
    void editCreatesOnlySamiAndReplaysBeforeCheckingVersion() {
        String id = Json.id(), chat = seed("demo-alice", id);
        var request =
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
        var response = edits.edit(chat, id, "demo-alice", request);
        assertThat(response.getMessages()).hasSize(1);
        assertThat(response.getMessages().getFirst().getRole()).isEqualTo(RoleEnum.SAMI);
        assertThat(ChatResponses.version(response.getMessages().getFirst().getDraft()))
                .isEqualTo(2);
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
                .thenThrow(new ApiException(503, "RESULT_LOOKUP_UNAVAILABLE", "Unavailable", true));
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
