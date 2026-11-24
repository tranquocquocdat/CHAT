package vn.sacompay.chat.topup;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;

import vn.sacompay.chat.demo.Fixtures;

import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:topup-api;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
            "chat.ai.provider=azure"
        })
@AutoConfigureMockMvc
@ActiveProfiles("local")
class TopupApiTest {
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
                        var request = JSON.readTree(exchange.getRequestBody());
                        String text = request.path("message").path("text").asText();
                        if (text.equals("error")) {
                            exchange.sendResponseHeaders(503, -1);
                            exchange.close();
                            return;
                        }
                        boolean transfer = Fixtures.normalize(text).startsWith("chuyen");
                        String intent = transfer ? "transfer.domestic" : "mobile.topup";
                        var fields = new LinkedHashMap<String, Object>();
                        if (!transfer)
                            for (String phone : List.of("0981234567", "0912345678"))
                                if (text.contains(phone))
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
                        for (var entry :
                                Map.of("50k", 50000, "100k", 100000, "70k", 70000).entrySet())
                            if (text.contains(entry.getKey()))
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
                        var response = new LinkedHashMap<String, Object>();
                        response.put("schema_version", 1);
                        response.put("request_id", request.path("request_id").asText());
                        response.put("intent", intent);
                        response.put(
                                "relation",
                                intent.equals(request.path("task_state").path("task_type").asText())
                                        ? "continue"
                                        : "new");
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
                                                .header("Authorization", "Bearer demo-alice"))
                                .andExpect(status().isCreated())
                                .andReturn()
                                .getResponse()
                                .getContentAsString())
                .path("chat_id")
                .asText();
    }

    Map<String, Object> text(String text) {
        return Map.of(
                "client_msg_id",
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
                                post("/sami/v1/chats/" + chat + "/messages")
                                        .header("Authorization", "Bearer demo-alice")
                                        .contentType("application/json")
                                        .content(JSON.writeValueAsString(body)))
                        .andExpect(status().is(expected))
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
    }

    JsonNode draft(JsonNode response) {
        for (JsonNode block : response.path("assistant_message").path("blocks"))
            if (block.has("draft")) return block.path("draft");
        throw new AssertionError("No draft: " + response);
    }

    Map<String, Object> edit(JsonNode draft, Map<String, Object> changes) {
        return Map.of(
                "client_msg_id",
                UUID.randomUUID().toString(),
                "type",
                "ACTION",
                "action",
                Map.of(
                        "type",
                        "EDIT_DRAFT",
                        "draft_id",
                        draft.path("draft_id").asText(),
                        "version",
                        draft.path("version").asInt(),
                        "changes",
                        changes));
    }

    @Test
    void persistsAndReplaysTwoTurnsWithTopupHistory() throws Exception {
        String chat = open();
        int before = calls.get();
        var first = send(chat, text("Nạp cho số 0981234567"), 200);
        var initial = draft(first);
        assertThat(first.size()).isEqualTo(6);
        assertThat(initial.path("phone_number").asText()).isEqualTo("0981234567");
        assertThat(initial.has("_task_type")).isFalse();
        assertThat(first.path("phase").asText()).isEqualTo("NEED_INFO");
        var payload = text("50k");
        var complete = send(chat, payload, 200);
        var ready = draft(complete);
        assertThat(ready.path("draft_id").asText()).isEqualTo(initial.path("draft_id").asText());
        assertThat(ready.path("version").asInt()).isEqualTo(2);
        assertThat(ready.path("amount").asLong()).isEqualTo(50000);
        assertThat(ready.path("total_amount").asLong()).isEqualTo(50000);
        assertThat(complete.path("phase").asText()).isEqualTo("ENOUGH_INFO");
        assertThat(send(chat, payload, 200)).isEqualTo(complete);
        assertThat(calls.get() - before).isEqualTo(2);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT task_type FROM transfer_draft WHERE draft_id=?",
                                String.class,
                                ready.path("draft_id").asText()))
                .isEqualTo("mobile.topup");
        String history =
                mvc.perform(
                                get("/sami/v1/chats/" + chat + "/messages?limit=2")
                                        .header("Authorization", "Bearer demo-alice"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        assertThat(history)
                .contains("topup_draft", "0981234567", "total_amount")
                .doesNotContain("_task_type");
        mvc.perform(
                        get("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-bob"))
                .andExpect(status().isNotFound());
    }

    @Test
    void actionsAreLocalVersionedAndTaskScoped() throws Exception {
        String chat = open();
        var ready = draft(send(chat, text("Nạp 50k cho 0981234567"), 200));
        int before = calls.get();
        var updated = draft(send(chat, edit(ready, Map.of("amount", 100000)), 200));
        assertThat(updated.path("version").asInt()).isEqualTo(2);
        assertThat(calls).hasValue(before);
        send(chat, edit(ready, Map.of("amount", 100000)), 409);
        send(chat, edit(updated, Map.of("bank_code", "VCB")), 400);
        send(chat, edit(updated, Map.of("phone_number", "invalid")), 400);
    }

    @Test
    void switchingClosesThePreviousTaskAndOldRetriesRemainStable() throws Exception {
        String chat = open();
        var payload = text("Chuyển mẹ 50k");
        var transfer = send(chat, payload, 200);
        var old = draft(transfer);
        var topup = draft(send(chat, text("Nạp 50k cho 0981234567"), 200));
        assertThat(topup.path("draft_id").asText()).isNotEqualTo(old.path("draft_id").asText());
        var stored =
                JSON.readTree(
                        jdbc.queryForObject(
                                "SELECT body_json FROM transfer_draft WHERE draft_id=?",
                                String.class,
                                old.path("draft_id").asText()));
        assertThat(stored.path("status").asText()).isEqualTo("CLOSED");
        send(chat, edit(old, Map.of("amount", 100000)), 409);
        assertThat(send(chat, payload, 200)).isEqualTo(transfer);
        var back = draft(send(chat, text("Chuyển mẹ 50k"), 200));
        assertThat(back.has("target_account")).isTrue();
        assertThat(back.has("phone_number")).isFalse();
    }

    @Test
    void aiErrorsPreserveAnExistingTopupAndCancellationClosesOnlyItsDraft() throws Exception {
        String chat = open();
        var ready = draft(send(chat, text("Nạp 50k cho 0981234567"), 200));
        var failure = send(chat, text("error"), 200);
        assertThat(draft(failure)).isEqualTo(ready);
        var cancelled = send(chat, text("Thôi hủy nạp tiền đi"), 200);
        assertThat(cancelled.path("assistant_message").path("active_draft").isNull()).isTrue();
        assertThat(cancelled.path("phase").asText()).isEqualTo("CHAT");
    }
}
