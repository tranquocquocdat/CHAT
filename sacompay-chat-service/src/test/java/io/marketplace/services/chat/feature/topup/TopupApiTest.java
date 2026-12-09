package io.marketplace.services.chat.feature.topup;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.sun.net.httpserver.HttpServer;

import io.marketplace.services.chat.client.banking.mock.Fixtures;
import io.marketplace.services.chat.client.transaction.TransactionResultClient;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.*;
import tools.jackson.databind.JsonNode;

import java.net.InetSocketAddress;
import java.util.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.atomic.AtomicInteger;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:topup-api;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
            "chat.ai.provider=azure"
        })
@AutoConfigureMockMvc
@ActiveProfiles({"local", "h2"})
class TopupApiTest {
    @MockitoBean TransactionResultClient transactionResultClient;
    @MockitoSpyBean Fixtures banking;

    static final ObjectMapper JSON = new ObjectMapper();
    static final AtomicInteger calls = new AtomicInteger();
    static final HttpServer ai;

    static {
        try {
            ai = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            ai.createContext(
                    "/internal/ai/v1/understand",
                    exchange -> {
                        calls.incrementAndGet();
                        JsonNode request = JSON.readTree(exchange.getRequestBody());
                        String text = request.path("message").path("text").asString();
                        if (text.equals("error")) {
                            exchange.sendResponseHeaders(503, -1);
                            exchange.close();
                            return;
                        }
                        boolean transfer = Fixtures.normalize(text).startsWith("chuyen");
                        String intent = transfer ? "transfer.domestic" : "mobile.topup";
                        LinkedHashMap<String, Object> fields = new LinkedHashMap<String, Object>();
                        if (!transfer) {
                            for (String phone : List.of("0981234567", "0912345678")) {
                                if (text.contains(phone)) {
                                    fields.put(
                                            "phone_number",
                                            List.of(
                                                    Map.of(
                                                            "value",
                                                            phone,
                                                            "evidence",
                                                            text,
                                                            "from",
                                                            "text")));
                                }
                            }
                        }
                        for (Entry<String, Integer> entry :
                                Map.of("50k", 50000, "100k", 100000, "70k", 70000).entrySet()) {
                            if (text.contains(entry.getKey())) {
                                fields.put(
                                        "amount",
                                        List.of(
                                                Map.of(
                                                        "value",
                                                        entry.getValue(),
                                                        "evidence",
                                                        text,
                                                        "from",
                                                        "text")));
                            }
                        }
                        LinkedHashMap<String, Object> response =
                                new LinkedHashMap<String, Object>();
                        response.put("schema_version", 1);
                        response.put("request_id", request.path("request_id").asString());
                        response.put("intent", intent);
                        response.put(
                                "relation",
                                intent.equals(
                                                request.path("task_state")
                                                        .path("task_type")
                                                        .asString())
                                        ? "continue"
                                        : request.has("task_state") ? "other" : "new");
                        response.put(
                                "change_type",
                                (" " + Fixtures.normalize(text) + " ").contains(" huy ")
                                        ? "cancel"
                                        : "fill");
                        response.put("language", "vi");
                        response.put("fields", fields);
                        response.put("meta", Map.of("prompt_version", "fixture.topup"));
                        byte[] bytes = JSON.writeValueAsBytes(response);
                        exchange.sendResponseHeaders(200, bytes.length);
                        exchange.getResponseBody().write(bytes);
                        exchange.close();
                    });
            ai.start();
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void aiProperties(DynamicPropertyRegistry props) {
        props.add("chat.ai.azure.base-url", () -> "http://127.0.0.1:" + ai.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        ai.stop(0);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    String open() throws Exception {
        return JSON.readTree(
                        mvc.perform(
                                        post("/sami/v1/chats")
                                                .header("X-Test-CustomerId", "demo-alice"))
                                .andExpect(status().isCreated())
                                .andReturn()
                                .getResponse()
                                .getContentAsString())
                .path("chatId")
                .asString();
    }

    Map<String, Object> text(String text) {
        return Map.of(
                "clientMessageId",
                UUID.randomUUID().toString(),
                "type",
                "TEXT",
                "text",
                text,
                "language",
                "vi");
    }

    JsonNode send(String chat, Map<String, Object> body, int expected) throws Exception {
        return JSON.readTree(
                mvc.perform(
                                (body.containsKey("requestId")
                                                ? patch(
                                                        "/sami/v1/chats/"
                                                                + chat
                                                                + "/drafts/"
                                                                + editDraftId)
                                                : post("/sami/v1/chats/" + chat + "/messages"))
                                        .header("X-Test-CustomerId", "demo-alice")
                                        .contentType("application/json")
                                        .content(JSON.writeValueAsString(body)))
                        .andExpect(status().is(expected))
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
    }

    JsonNode draft(JsonNode response) {
        return response.path("messages").get(response.path("messages").size() - 1).path("draft");
    }

    private String editDraftId;

    Map<String, Object> edit(JsonNode draft, Map<String, Object> changes) {
        editDraftId = draft.path("draftId").asString();
        return Map.of(
                "requestId",
                UUID.randomUUID().toString(),
                "version",
                draft.path("version").asInt(),
                "changes",
                changes);
    }

    @Test
    void cancellingTransferThenStartingTopupKeepsBothDraftsAndReplaysWithoutMoreAiCalls()
            throws Exception {
        String chat = open();
        Map<String, Object> transferRequest = text("Chuyển mẹ 50k");
        JsonNode transferResponse = send(chat, transferRequest, 200);
        JsonNode transfer = draft(transferResponse);
        Map<String, Object> cancelRequest = text("Chuyển tiền hủy");
        JsonNode cancelled = send(chat, cancelRequest, 200);
        assertThat(draft(cancelled).isNull()).isTrue();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT current_draft_id FROM chat_session WHERE chat_id=?",
                                String.class,
                                chat))
                .isNull();

        Map<String, Object> topupRequest = text("Nạp cho số 0981234567");
        JsonNode topupResponse = send(chat, topupRequest, 200);
        JsonNode topup = draft(topupResponse);
        assertThat(topup.path("draftId").asString())
                .isNotEqualTo(transfer.path("draftId").asString());
        assertThat(topup.path("amount").isNull()).isTrue();
        assertThat(topup.path("missingFields").toString()).contains("amount");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT current_draft_id FROM chat_session WHERE chat_id=?",
                                String.class,
                                chat))
                .isEqualTo(topup.path("draftId").asString());
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM transfer_draft WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isEqualTo(2);
        JsonNode storedOld =
                JSON.readTree(
                        jdbc.queryForObject(
                                "SELECT body_json FROM transfer_draft WHERE draft_id=?",
                                String.class,
                                transfer.path("draftId").asString()));
        assertThat(storedOld.path("status").asString()).isEqualTo("CLOSED");
        assertThat(storedOld.path("amount").asLong()).isEqualTo(50000L);
        int aiCalls = calls.get();
        int messageCount =
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM chat_message WHERE chat_id=?", Integer.class, chat);
        int version =
                jdbc.queryForObject(
                        "SELECT version FROM transfer_draft WHERE draft_id=?",
                        Integer.class,
                        topup.path("draftId").asString());
        assertThat(send(chat, cancelRequest, 200)).isEqualTo(cancelled);
        assertThat(send(chat, transferRequest, 200)).isEqualTo(transferResponse);
        assertThat(send(chat, topupRequest, 200)).isEqualTo(topupResponse);
        assertThat(calls).hasValue(aiCalls);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_message WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isEqualTo(messageCount);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT version FROM transfer_draft WHERE draft_id=?",
                                Integer.class,
                                topup.path("draftId").asString()))
                .isEqualTo(version);
        String history =
                mvc.perform(
                                get("/sami/v1/chats/" + chat + "/messages?limit=100")
                                        .header("X-Test-CustomerId", "demo-alice"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        assertThat(history)
                .contains(transfer.path("draftId").asString(), topup.path("draftId").asString());
    }

    @Test
    void failedBankingLookupDuringReplacementDoesNotCloseTheCurrentDraft() throws Exception {
        String chat = open();
        JsonNode transfer = draft(send(chat, text("Chuyển mẹ 50k"), 200));
        String id = transfer.path("draftId").asString();
        String stored =
                jdbc.queryForObject(
                        "SELECT body_json FROM transfer_draft WHERE draft_id=?", String.class, id);
        int version =
                jdbc.queryForObject(
                        "SELECT version FROM transfer_draft WHERE draft_id=?", Integer.class, id);
        org.mockito.Mockito.doThrow(new IllegalStateException("Banking unavailable"))
                .when(banking)
                .accounts("demo-alice");
        Map<String, Object> request = text("Nạp cho số 0981234567");
        JsonNode response = send(chat, request, 200);
        assertThat(draft(response)).isEqualTo(transfer);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT current_draft_id FROM chat_session WHERE chat_id=?",
                                String.class,
                                chat))
                .isEqualTo(id);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT body_json FROM transfer_draft WHERE draft_id=?",
                                String.class,
                                id))
                .isEqualTo(stored);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT version FROM transfer_draft WHERE draft_id=?",
                                Integer.class,
                                id))
                .isEqualTo(version);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM transfer_draft WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isEqualTo(1);
        int aiCalls = calls.get();
        assertThat(send(chat, request, 200)).isEqualTo(response);
        assertThat(calls).hasValue(aiCalls);
    }

    @Test
    void persistsAndReplaysTwoTurnsWithTopupHistory() throws Exception {
        String chat = open();
        int before = calls.get();
        JsonNode first = send(chat, text("Nạp cho số 0981234567"), 200);
        JsonNode initial = draft(first);
        assertThat(first.size()).isEqualTo(2);
        assertThat(initial.path("phoneNumber").asString()).isEqualTo("0981234567");
        assertThat(initial.has("_task_type")).isFalse();
        assertThat(initial.path("taskType").asString()).isEqualTo("mobile.topup");
        assertThat(initial.path("status").asString()).isEqualTo("PENDING_INPUT");
        Map<String, Object> payload = text("50k");
        JsonNode complete = send(chat, payload, 200);
        JsonNode ready = draft(complete);
        assertThat(ready.path("draftId").asString()).isEqualTo(initial.path("draftId").asString());
        assertThat(ready.path("version").asInt()).isEqualTo(2);
        assertThat(ready.path("amount").asLong()).isEqualTo(50000);
        assertThat(ready.path("totalAmount").asLong()).isEqualTo(50000);
        assertThat(ready.path("status").asString()).isEqualTo("PENDING_CONFIRM");
        assertThat(send(chat, payload, 200)).isEqualTo(complete);
        assertThat(calls.get() - before).isEqualTo(2);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT task_type FROM transfer_draft WHERE draft_id=?",
                                String.class,
                                ready.path("draftId").asString()))
                .isEqualTo("mobile.topup");
        String history =
                mvc.perform(
                                get("/sami/v1/chats/" + chat + "/messages?limit=2")
                                        .header("X-Test-CustomerId", "demo-alice"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        assertThat(history)
                .contains("mobile.topup", "0981234567", "totalAmount")
                .doesNotContain("_task_type", "blocks", "active_draft");
        mvc.perform(
                        get("/sami/v1/chats/" + chat + "/messages")
                                .header("X-Test-CustomerId", "demo-bob"))
                .andExpect(status().isNotFound());
    }

    @Test
    void actionsAreLocalVersionedAndTaskScoped() throws Exception {
        String chat = open();
        JsonNode ready = draft(send(chat, text("Nạp 50k cho 0981234567"), 200));
        int before = calls.get();
        JsonNode updated = draft(send(chat, edit(ready, Map.of("amount", 100000)), 200));
        assertThat(updated.path("version").asInt()).isEqualTo(2);
        assertThat(calls).hasValue(before);
        send(chat, edit(ready, Map.of("amount", 100000)), 409);
        send(chat, edit(updated, Map.of("bankCode", "VCB")), 400);
        send(chat, edit(updated, Map.of("phoneNumber", "invalid")), 400);
    }

    @Test
    void switchingClosesThePreviousTaskAndOldRetriesRemainStable() throws Exception {
        String chat = open();
        Map<String, Object> payload = text("Chuyển mẹ 50k");
        JsonNode transfer = send(chat, payload, 200);
        JsonNode old = draft(transfer);
        JsonNode topup = draft(send(chat, text("Nạp 50k cho 0981234567"), 200));
        assertThat(topup.path("draftId").asString()).isNotEqualTo(old.path("draftId").asString());
        JsonNode stored =
                JSON.readTree(
                        jdbc.queryForObject(
                                "SELECT body_json FROM transfer_draft WHERE draft_id=?",
                                String.class,
                                old.path("draftId").asString()));
        assertThat(stored.path("status").asString()).isEqualTo("CLOSED");
        send(chat, edit(old, Map.of("amount", 100000)), 409);
        assertThat(send(chat, payload, 200)).isEqualTo(transfer);
        JsonNode back = draft(send(chat, text("Chuyển mẹ 50k"), 200));
        assertThat(back.has("targetAccount")).isTrue();
        assertThat(back.has("phoneNumber")).isFalse();
    }

    @Test
    void switchingAwayFromTopupMissingPhoneDoesNotKeepItsMissingFieldsOrAmount() throws Exception {
        String chat = open();
        Map<String, Object> originalPayload = text("Nạp 100k");
        JsonNode originalResponse = send(chat, originalPayload, 200);
        JsonNode topup = draft(originalResponse);
        assertThat(topup.path("missingFields").toString()).contains("phone_number");
        JsonNode transfer = draft(send(chat, text("chuyển tiền cho anh NAM"), 200));
        assertThat(transfer.path("taskType").asString()).isEqualTo("transfer.domestic");
        assertThat(transfer.path("draftId").asString())
                .isNotEqualTo(topup.path("draftId").asString());
        assertThat(transfer.path("missingFields").toString()).doesNotContain("phone_number");
        assertThat(transfer.path("amount").isNull() || transfer.path("amount").isMissingNode())
                .isTrue();
        JsonNode stored =
                JSON.readTree(
                        jdbc.queryForObject(
                                "SELECT body_json FROM transfer_draft WHERE draft_id=?",
                                String.class,
                                topup.path("draftId").asString()));
        assertThat(stored.path("status").asString()).isEqualTo("CLOSED");
        assertThat(send(chat, originalPayload, 200)).isEqualTo(originalResponse);
    }

    @Test
    void aiErrorsPreserveAnExistingTopupAndCancellationClosesOnlyItsDraft() throws Exception {
        String chat = open();
        JsonNode ready = draft(send(chat, text("Nạp 50k cho 0981234567"), 200));
        JsonNode failure = send(chat, text("error"), 200);
        assertThat(draft(failure)).isEqualTo(ready);
        JsonNode cancelled = send(chat, text("Thôi hủy nạp tiền đi"), 200);
        assertThat(cancelled.path("messages").get(1).has("draft")).isTrue();
        assertThat(draft(cancelled).isNull()).isTrue();
    }
}
