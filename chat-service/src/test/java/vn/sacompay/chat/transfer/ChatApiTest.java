package vn.sacompay.chat.transfer;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;

import vn.sacompay.chat.api.dto.CanonicalPayload;
import vn.sacompay.chat.application.ProcessedTurn;
import vn.sacompay.chat.persistence.ChatRepository;
import vn.sacompay.chat.support.ApiException;
import vn.sacompay.chat.support.Json;

import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

@SpringBootTest(
        properties = {
            "debug=false",
            "logging.level.org.springframework=WARN",
            "chat.fixture-dataset=legacy"
        })
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ChatApiTest {
    static HttpServer ai;
    static final ObjectMapper JSON = new ObjectMapper();
    static final AtomicReference<JsonNode> sent = new AtomicReference<>();
    static final CountDownLatch slowEntered = new CountDownLatch(1);
    static final CountDownLatch slowRelease = new CountDownLatch(1);

    static {
        try {
            ai = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            ai.createContext(
                    "/internal/ai/v1/understand",
                    exchange -> {
                        JsonNode in = JSON.readTree(exchange.getRequestBody());
                        sent.set(in);
                        String text = in.path("message").path("text").asText("");
                        try {
                            if (text.equals("slow")) {
                                slowEntered.countDown();
                                slowRelease.await(5, TimeUnit.SECONDS);
                            }
                            if (text.equals("error") || text.equals("mock:http-error")) {
                                exchange.sendResponseHeaders(503, -1);
                                return;
                            }
                            Map<String, Object> fields = new LinkedHashMap<>();
                            if (text.contains("500k")
                                    && (!in.path("task_state").isNull()
                                            || in.path("message").path("image").path("qr").size()
                                                    > 0))
                                fields.put(
                                        "amount",
                                        List.of(
                                                Map.of(
                                                        "value",
                                                        500000,
                                                        "evidence",
                                                        "500k",
                                                        "from",
                                                        "text")));
                            if (text.contains("600k"))
                                fields.put(
                                        "amount",
                                        List.of(
                                                Map.of(
                                                        "value",
                                                        600000,
                                                        "evidence",
                                                        "600k",
                                                        "from",
                                                        "text")));
                            if (text.equals("hallucinate"))
                                fields.put(
                                        "amount",
                                        List.of(
                                                Map.of(
                                                        "value",
                                                        999999,
                                                        "evidence",
                                                        "500k",
                                                        "from",
                                                        "text")));
                            if (text.equals("500k hoặc 600k"))
                                fields.put(
                                        "amount",
                                        List.of(
                                                Map.of(
                                                        "value",
                                                        500000,
                                                        "evidence",
                                                        "500k",
                                                        "from",
                                                        "text"),
                                                Map.of(
                                                        "value",
                                                        600000,
                                                        "evidence",
                                                        "600k",
                                                        "from",
                                                        "text")));
                            if (text.contains("VCB"))
                                fields.put(
                                        "bank",
                                        List.of(
                                                Map.of(
                                                        "value",
                                                        "VCB",
                                                        "evidence",
                                                        "VCB",
                                                        "from",
                                                        "text")));
                            if (text.contains("STK 0123456789"))
                                fields.put(
                                        "account_no",
                                        List.of(
                                                Map.of(
                                                        "value",
                                                        "0123456789",
                                                        "evidence",
                                                        "0123456789",
                                                        "from",
                                                        "text")));
                            if (text.contains("MB"))
                                fields.put(
                                        "bank",
                                        List.of(
                                                Map.of(
                                                        "value",
                                                        "MB",
                                                        "evidence",
                                                        "MB",
                                                        "from",
                                                        "text")));
                            if (text.contains("STK 0000123456"))
                                fields.put(
                                        "account_no",
                                        List.of(
                                                Map.of(
                                                        "value",
                                                        "0000123456",
                                                        "evidence",
                                                        "0000123456",
                                                        "from",
                                                        "text")));
                            if (text.matches("[0-9]{6,19}")) {
                                JsonNode asked =
                                        in.path("task_state")
                                                .path("last_question")
                                                .path("asked_fields");
                                for (JsonNode field : asked) {
                                    if (field.asText().equals("account_no"))
                                        fields.put(
                                                "account_no",
                                                List.of(
                                                        Map.of(
                                                                "value",
                                                                text,
                                                                "evidence",
                                                                text,
                                                                "from",
                                                                "text")));
                                    if (field.asText().equals("amount"))
                                        fields.put(
                                                "amount",
                                                List.of(
                                                        Map.of(
                                                                "value",
                                                                Long.parseLong(text),
                                                                "evidence",
                                                                text,
                                                                "from",
                                                                "text")));
                                }
                            }
                            Map<String, Object> out = new LinkedHashMap<>();
                            out.put("schema_version", 1);
                            out.put("request_id", in.path("request_id").asText());
                            out.put(
                                    "intent",
                                    text.equals("hello") ? "unknown" : "transfer.domestic");
                            out.put(
                                    "relation",
                                    in.path("task_state").isNull() ? "new" : "continue");
                            out.put(
                                    "change_type",
                                    text.equals("thôi không chuyển nữa") ? "cancel" : "fill");
                            out.put("language", "vi");
                            out.put("fields", fields);
                            out.put("meta", Map.of("prompt_version", "test.v1"));
                            byte[] bytes = JSON.writeValueAsBytes(out);
                            exchange.getResponseHeaders().set("Content-Type", "application/json");
                            exchange.sendResponseHeaders(200, bytes.length);
                            exchange.getResponseBody().write(bytes);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        } finally {
                            exchange.close();
                        }
                    });
            ai.setExecutor(Executors.newCachedThreadPool());
            ai.start();
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void config(DynamicPropertyRegistry r) {
        r.add(
                "spring.datasource.url",
                () -> "jdbc:h2:mem:chat_test;MODE=Oracle;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        r.add("chat.ai.azure.base-url", () -> "http://127.0.0.1:" + ai.getAddress().getPort());
        r.add("chat.image-dir", () -> "./target/test-images");
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ChatRepository repository;
    @Autowired TransferProcessor processor;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired Json codec;

    @Test
    void demoCatalogRequiresAuthAndFollowsTheSelectedOwnerWithoutCreatingChat() throws Exception {
        Integer before = jdbc.queryForObject("SELECT COUNT(*) FROM chat_session", Integer.class);
        mvc.perform(get("/sami/v1/demo/catalog")).andExpect(status().isUnauthorized());
        mvc.perform(get("/sami/v1/demo/catalog").header("Authorization", "Bearer demo-alice"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.dataset").value("legacy"))
                .andExpect(jsonPath("$.banks.length()").value(2))
                .andExpect(jsonPath("$.beneficiaries.length()").value(1))
                .andExpect(jsonPath("$.beneficiaries[0].display_name").value("Mẹ"))
                .andExpect(jsonPath("$.beneficiaries[0].account_no").value("0123456789"));
        mvc.perform(get("/sami/v1/demo/catalog").header("Authorization", "Bearer demo-empty"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.beneficiaries.length()").value(0));
        mvc.perform(get("/sami/v1/demo/catalog").header("Authorization", "Bearer demo-duplicate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.beneficiaries.length()").value(2));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM chat_session", Integer.class))
                .isEqualTo(before);
    }

    String open(String token) throws Exception {
        return json.readTree(
                        mvc.perform(
                                        post("/sami/v1/chats")
                                                .header("Authorization", "Bearer " + token))
                                .andExpect(status().isCreated())
                                .andReturn()
                                .getResponse()
                                .getContentAsString())
                .path("chat_id")
                .asText();
    }

    JsonNode send(String chat, String id, String text) throws Exception {
        return sendAs(chat, id, text, "demo-alice");
    }

    JsonNode sendAs(String chat, String id, String text, String token) throws Exception {
        return json.readTree(
                mvc.perform(
                                post("/sami/v1/chats/" + chat + "/messages")
                                        .header("Authorization", "Bearer " + token)
                                        .contentType("application/json")
                                        .content(
                                                json.writeValueAsString(
                                                        Map.of(
                                                                "client_msg_id",
                                                                id,
                                                                "type",
                                                                "TEXT",
                                                                "text",
                                                                text))))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
    }

    JsonNode draft(JsonNode response) {
        for (JsonNode block : response.path("assistant_message").path("blocks"))
            if (block.path("type").asText().equals("transfer_draft")) return block.path("draft");
        throw new AssertionError("Missing transfer draft");
    }

    @Test
    void completedTurnContainsContentOnceAndMatchesTheStoredAssistantMessage() throws Exception {
        String chat = open("demo-alice");
        JsonNode response = send(chat, "simple-response", "Chuyển mẹ tiền chợ");
        assertThat(response.has("blocks")).isFalse();
        assertThat(response.has("active_draft")).isFalse();
        assertThat(response.has("draft_status")).isFalse();
        assertThat(response.size()).isEqualTo(6);
        for (String field :
                List.of(
                        "sources",
                        "field_states",
                        "review_ready",
                        "is_new_recipient",
                        "source_options",
                        "action_button"))
            assertThat(draft(response).has(field)).as(field).isFalse();
        JsonNode assistant = response.path("assistant_message");
        assertThat(assistant.path("blocks").isArray()).isTrue();
        assertThat(assistant.path("active_draft").path("draft_id").asText()).isNotBlank();
        JsonNode history =
                json.readTree(
                        json.writeValueAsString(repository.history(chat, "demo-alice", 20, null)));
        assertThat(history.path("items").get(history.path("items").size() - 1))
                .isEqualTo(assistant);
        assertThat(send(chat, "simple-response", "Chuyển mẹ tiền chợ")).isEqualTo(response);
    }

    @Test
    void localeHeaderLocalizesGreetingAndValidationErrors() {
        try {
            String opened =
                    mvc.perform(
                                    post("/sami/v1/chats")
                                            .header("Authorization", "Bearer demo-alice")
                                            .header("Accept-Language", "en-US"))
                            .andExpect(status().isCreated())
                            .andReturn()
                            .getResponse()
                            .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            assertThat(
                            json.readTree(opened)
                                    .path("messages")
                                    .get(0)
                                    .path("blocks")
                                    .get(0)
                                    .path("content")
                                    .asText())
                    .contains("Hello");
            String chat = json.readTree(opened).path("chat_id").asText();
            mvc.perform(
                            post("/sami/v1/chats/" + chat + "/messages")
                                    .header("Authorization", "Bearer demo-alice")
                                    .header("Accept-Language", "en")
                                    .contentType("application/json")
                                    .content(
                                            "{\"client_msg_id\":\"invalid\",\"type\":\"TEXT\",\"text\":\"\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            jsonPath("$.message").value("A TEXT message requires text content."));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void bodyLanguageOverridesHeaderAndReplayKeepsOriginalContent() throws Exception {
        String chat = open("demo-alice");
        String payload =
                json.writeValueAsString(
                        Map.of(
                                "client_msg_id",
                                "localized",
                                "type",
                                "TEXT",
                                "text",
                                "Chuyển mẹ tiền chợ",
                                "language",
                                "en"));
        JsonNode first =
                json.readTree(
                        mvc.perform(
                                        post("/sami/v1/chats/" + chat + "/messages")
                                                .header("Authorization", "Bearer demo-alice")
                                                .header("Accept-Language", "vi")
                                                .contentType("application/json")
                                                .content(payload))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        assertThat(first.path("assistant_message").path("blocks").get(0).path("content").asText())
                .isEqualTo("How much would you like to transfer?");
        JsonNode replay =
                json.readTree(
                        mvc.perform(
                                        post("/sami/v1/chats/" + chat + "/messages")
                                                .header("Authorization", "Bearer demo-alice")
                                                .header("Accept-Language", "vi")
                                                .contentType("application/json")
                                                .content(payload))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        assertThat(replay).isEqualTo(first);
        assertThat(
                        send(chat, "next-vi", "500k")
                                .path("assistant_message")
                                .path("blocks")
                                .get(0)
                                .path("content")
                                .asText())
                .contains("Quý khách");
    }

    @Test
    void twoTurnsUpdateOneDraftAndReplayPreservesIdsAndVersions() throws Exception {
        String c = open("demo-alice");
        JsonNode first = send(c, "a", "Chuyển mẹ tiền chợ");
        assertThat(draft(first).path("amount").isNull()).isTrue();
        assertThat(draft(first).path("target_account").asText()).isEqualTo("0123456789");
        JsonNode second = send(c, "b", "500k");
        assertThat(draft(second).path("draft_id")).isEqualTo(draft(first).path("draft_id"));
        assertThat(draft(second).path("version").asInt()).isEqualTo(2);
        assertThat(draft(second).path("amount").asLong()).isEqualTo(500000);
        assertThat(second.path("phase").asText()).isEqualTo("ENOUGH_INFO");
        String draftId = draft(first).path("draft_id").asText();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM transfer_draft WHERE chat_id=?",
                                Integer.class,
                                c))
                .isEqualTo(1);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT version FROM transfer_draft WHERE draft_id=?",
                                Integer.class,
                                draftId))
                .isEqualTo(2);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT current_draft_id FROM chat_session WHERE chat_id=?",
                                String.class,
                                c))
                .isEqualTo(draftId);
        JsonNode history =
                json.readTree(
                        json.writeValueAsString(repository.history(c, "demo-alice", 20, null)));
        JsonNode historicalFirst = null;
        for (JsonNode item : history.path("items"))
            if (item.path("message_id").equals(first.path("assistant_message").path("message_id")))
                historicalFirst = item;
        assertThat(historicalFirst).isEqualTo(first.path("assistant_message"));
        assertThat(send(c, "a", "Chuyển mẹ tiền chợ")).isEqualTo(first);
        assertThat(send(c, "b", "500k")).isEqualTo(second);
        assertThat(sent.get().path("task_state").path("missing").get(0).asText())
                .isEqualTo("amount");
        assertThat(sent.get().toString())
                .doesNotContain(
                        "demo-alice",
                        "0123456789",
                        "source_account",
                        "beneficiary_ref",
                        "account_ref");
        mvc.perform(
                        post("/sami/v1/chats/" + c + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(
                                        "{\"client_msg_id\":\"b\",\"type\":\"TEXT\",\"text\":\"600k\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
    }

    @Test
    void typedEditsFenceVersionsAvoidAiAndPersistActiveDraftClosure() throws Exception {
        String chat = open("demo-alice");
        JsonNode first = send(chat, "initial", "Chuyển mẹ tiền chợ");
        JsonNode lastAi = sent.get();
        Map<String, Object> action =
                Map.of(
                        "type",
                        "EDIT_DRAFT",
                        "draft_id",
                        draft(first).path("draft_id").asText(),
                        "version",
                        draft(first).path("version").asInt(),
                        "changes",
                        Map.of("amount", 500000, "reference", "tien cho"));
        String edit =
                json.writeValueAsString(
                        Map.of("client_msg_id", "edit", "type", "ACTION", "action", action));
        JsonNode edited =
                json.readTree(
                        mvc.perform(
                                        post("/sami/v1/chats/" + chat + "/messages")
                                                .header("Authorization", "Bearer demo-alice")
                                                .contentType("application/json")
                                                .content(edit))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString());
        assertThat(sent.get()).isSameAs(lastAi);
        assertThat(edited.path("phase").asText()).isEqualTo("ENOUGH_INFO");
        assertThat(edited.path("assistant_message").path("active_draft").path("version").asInt())
                .isEqualTo(2);
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(edit.replace("\"edit\"", "\"stale-edit\"")))
                .andExpect(status().isConflict());
        JsonNode closed = send(chat, "cancel", "thôi không chuyển nữa");
        assertThat(closed.path("assistant_message").path("active_draft").isNull()).isTrue();
        assertThat(closed.path("phase").asText()).isEqualTo("CHAT");
        assertThat(send(chat, "cancel", "thôi không chuyển nữa")).isEqualTo(closed);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT current_draft_id FROM chat_session WHERE chat_id=?",
                                String.class,
                                chat))
                .isNull();
        JsonNode ambiguous = send(chat, "bare-amount", "500k");
        assertThat(ambiguous.path("phase").asText()).isEqualTo("CHAT");
        assertThat(ambiguous.path("assistant_message").path("active_draft").isNull()).isTrue();
        JsonNode next = send(chat, "next", "Chuyển 500k");
        assertThat(draft(next).path("draft_id")).isNotEqualTo(draft(first).path("draft_id"));
        assertThat(draft(next).path("version").asInt()).isEqualTo(1);
        assertThat(draft(next).path("target_account").isNull()).isTrue();
        JsonNode history =
                json.readTree(
                        mvc.perform(
                                        get("/sami/v1/chats/" + chat + "/messages")
                                                .header("Authorization", "Bearer demo-alice"))
                                .andReturn()
                                .getResponse()
                                .getContentAsString());
        assertThat(history.path("items").findValues("active_draft")).contains(json.nullNode());
    }

    @Test
    void rejectsOversizedTextAndMalformedEditsBeforeAcquiringTurn() throws Exception {
        String chat = open("demo-alice");
        for (var payload :
                List.of(
                        Map.of("client_msg_id", "long", "type", "TEXT", "text", "a".repeat(501)),
                        Map.of(
                                "client_msg_id",
                                "bad",
                                "type",
                                "ACTION",
                                "action",
                                Map.of(
                                        "type",
                                        "EDIT_DRAFT",
                                        "draft_id",
                                        "d",
                                        "version",
                                        1,
                                        "changes",
                                        Map.of("amount", 500.5)))))
            mvc.perform(
                            post("/sami/v1/chats/" + chat + "/messages")
                                    .header("Authorization", "Bearer demo-alice")
                                    .contentType("application/json")
                                    .content(json.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest());
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_turn WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isZero();
    }

    @Test
    void historyUsesSequenceCursorAndRejectsOtherOwnersAndForeignCursors() throws Exception {
        String c = open("demo-alice");
        send(c, "a", "Chuyển mẹ tiền chợ");
        send(c, "b", "500k");
        JsonNode p =
                json.readTree(
                        mvc.perform(
                                        get("/sami/v1/chats/" + c + "/messages?limit=2")
                                                .header("Authorization", "Bearer demo-alice"))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString());
        assertThat(p.path("items").size()).isEqualTo(2);
        assertThat(p.path("has_more").asBoolean()).isTrue();
        long oldest = p.path("items").get(0).path("sequence").asLong();
        send(c, "new", "hello");
        JsonNode old =
                json.readTree(
                        mvc.perform(
                                        get("/sami/v1/chats/" + c + "/messages")
                                                .param("limit", "2")
                                                .param("before", p.path("next_cursor").asText())
                                                .header("Authorization", "Bearer demo-alice"))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString());
        assertThat(old.path("items").get(1).path("sequence").asLong()).isLessThan(oldest);
        String other = open("demo-alice");
        mvc.perform(
                        get("/sami/v1/chats/" + other + "/messages")
                                .param("before", p.path("next_cursor").asText())
                                .header("Authorization", "Bearer demo-alice"))
                .andExpect(status().isBadRequest());
        mvc.perform(
                        get("/sami/v1/chats/" + c + "/messages")
                                .header("Authorization", "Bearer demo-bob"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/sami/v1/chats/" + c).header("Authorization", "Bearer demo-bob"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/sami/v1/chats/" + c + "/messages")).andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateAliasRequiresCurrentVersionSelection() throws Exception {
        String c = open("demo-duplicate");
        JsonNode first = sendAs(c, "a", "Chuyển mẹ tiền chợ", "demo-duplicate");
        assertThat(first.path("phase").asText()).isEqualTo("NEED_SELECTION");
        JsonNode list = null;
        for (JsonNode b : first.path("assistant_message").path("blocks"))
            if (b.path("type").asText().equals("option_list")) list = b;
        Map<String, Object> action =
                Map.of(
                        "draft_id",
                        draft(first).path("draft_id").asText(),
                        "version",
                        1,
                        "option_ref",
                        list.path("options").get(1).path("ref").asText());
        String payload =
                json.writeValueAsString(
                        Map.of("client_msg_id", "choice", "type", "ACTION", "action", action));
        JsonNode chosen =
                json.readTree(
                        mvc.perform(
                                        post("/sami/v1/chats/" + c + "/messages")
                                                .header("Authorization", "Bearer demo-duplicate")
                                                .contentType("application/json")
                                                .content(payload))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString());
        assertThat(draft(chosen).path("target_account").asText()).isEqualTo("0000123456");
        mvc.perform(
                        post("/sami/v1/chats/" + c + "/messages")
                                .header("Authorization", "Bearer demo-duplicate")
                                .contentType("application/json")
                                .content(payload.replace("choice", "stale")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_OPTION"));
    }

    @Test
    void concurrentTurnConflictsAndClosedSessionFencesSlowWorker() throws Exception {
        String c = open("demo-alice");
        ExecutorService worker = Executors.newSingleThreadExecutor();
        Future<Integer> pending =
                worker.submit(
                        () ->
                                mvc.perform(
                                                post("/sami/v1/chats/" + c + "/messages")
                                                        .header(
                                                                "Authorization",
                                                                "Bearer demo-alice")
                                                        .contentType("application/json")
                                                        .content(
                                                                "{\"client_msg_id\":\"slow\",\"type\":\"TEXT\",\"text\":\"slow\"}"))
                                        .andReturn()
                                        .getResponse()
                                        .getStatus());
        assertThat(slowEntered.await(3, TimeUnit.SECONDS)).isTrue();
        mvc.perform(
                        post("/sami/v1/chats/" + c + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(
                                        "{\"client_msg_id\":\"next\",\"type\":\"TEXT\",\"text\":\"500k\"}"))
                .andExpect(status().isConflict());
        mvc.perform(delete("/sami/v1/chats/" + c).header("Authorization", "Bearer demo-alice"))
                .andExpect(status().isNoContent());
        assertThat(
                        jdbc.queryForObject(
                                "SELECT state FROM chat_turn WHERE chat_id=? AND client_message_id='slow'",
                                String.class,
                                c))
                .isEqualTo("FAILED");
        slowRelease.countDown();
        assertThat(pending.get(5, TimeUnit.SECONDS)).isEqualTo(404);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT state FROM chat_turn WHERE chat_id=? AND client_message_id='slow'",
                                String.class,
                                c))
                .isEqualTo("FAILED");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_message WHERE chat_id=?",
                                Integer.class,
                                c))
                .isEqualTo(2);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM transfer_draft WHERE chat_id=?",
                                Integer.class,
                                c))
                .isZero();
        worker.shutdownNow();
        mvc.perform(
                        get("/sami/v1/chats/" + c + "/messages")
                                .header("Authorization", "Bearer demo-alice"))
                .andExpect(status().isNotFound());
    }

    @Test
    void unverifiedAmountsAndAiFailureCannotCompleteDraft() throws Exception {
        String c = open("demo-alice");
        send(c, "a", "Chuyển mẹ tiền chợ");
        assertThat(draft(send(c, "bad", "hallucinate")).path("amount").isNull()).isTrue();
        JsonNode error = send(c, "err", "error");
        assertThat(error.path("phase").asText()).isEqualTo("NEED_INFO");
        assertThat(send(c, "err", "error")).isEqualTo(error);
    }

    @Test
    void differingVerifiedAmountsInvalidatePreviouslyCompleteDraft() throws Exception {
        String c = open("demo-alice");
        send(c, "a", "Chuyển mẹ tiền chợ");
        send(c, "b", "500k");
        JsonNode result = send(c, "ambiguous", "500k hoặc 600k");
        assertThat(draft(result).path("amount").isNull()).isTrue();
        assertThat(result.path("phase").asText()).isEqualTo("NEED_SELECTION");
    }

    @Test
    void explicitVerifiedDestinationResolvesBeneficiaryAmbiguity() throws Exception {
        String c = open("demo-duplicate");
        sendAs(c, "a", "Chuyển mẹ tiền chợ", "demo-duplicate");
        JsonNode result = sendAs(c, "b", "VCB STK 0123456789 500k", "demo-duplicate");
        assertThat(result.path("phase").asText()).isEqualTo("ENOUGH_INFO");
        assertThat(draft(result).path("status").asText()).isEqualTo("PENDING_CONFIRM");
        assertThat(result.path("assistant_message").path("blocks").findValuesAsText("type"))
                .doesNotContain("option_list");
    }

    @Test
    void explicitDestinationCorrectionTakesPrecedenceOverAlias() throws Exception {
        String c = open("demo-alice");
        send(c, "a", "Chuyển mẹ tiền chợ");
        JsonNode result = send(c, "b", "đổi mẹ sang MB STK 0000123456 500k");
        assertThat(draft(result).path("target_bank").path("code").asText()).isEqualTo("970422");
        assertThat(draft(result).path("target_account").asText()).isEqualTo("0000123456");
        assertThat(draft(result).path("beneficiary_name").asText()).isEqualTo("TRAN THI MAI");
    }

    @Test
    void emptyContactsAskBankThenAccountThenAmountWithoutTreatingAccountAsMoney() throws Exception {
        String c = open("demo-empty");
        sendAs(c, "a", "Chuyển mẹ tiền chợ", "demo-empty");
        sendAs(c, "b", "VCB", "demo-empty");
        assertThat(sent.get().path("task_state").path("last_question").path("asked_fields"))
                .isEqualTo(json.readTree("[\"bank\"]"));
        JsonNode account = sendAs(c, "c", "0123456789", "demo-empty");
        assertThat(draft(account).path("target_account").asText()).isEqualTo("0123456789");
        assertThat(draft(account).path("amount").isNull()).isTrue();
        JsonNode complete = sendAs(c, "d", "500k", "demo-empty");
        assertThat(draft(complete).path("amount").asLong()).isEqualTo(500000);
        assertThat(complete.path("phase").asText()).isEqualTo("ENOUGH_INFO");
    }

    @Test
    void expiredAttemptIsReclaimedOnceAndLateOwnerCannotWrite() throws Exception {
        String c = open("demo-alice");
        Map<String, Object> payload =
                Map.of("client_msg_id", "recover", "type", "TEXT", "text", "Chuyển mẹ tiền chợ");
        String hash = CanonicalPayload.hash(json.valueToTree(payload), codec.mapper);
        ChatRepository.Started old =
                repository.start(
                        c,
                        "demo-alice",
                        json.convertValue(payload, vn.sacompay.chat.api.dto.MessageRequest.class),
                        hash);
        jdbc.update("UPDATE chat_turn SET deadline=0 WHERE turn_id=?", old.turn());
        ChatRepository.Started reclaimed =
                repository.start(
                        c,
                        "demo-alice",
                        json.convertValue(payload, vn.sacompay.chat.api.dto.MessageRequest.class),
                        hash);
        ProcessedTurn result = processor.render(processor.newDraft(), new ArrayList<>());
        assertThatThrownBy(() -> repository.finish(c, "demo-alice", old, result))
                .isInstanceOf(ApiException.class);
        var complete = repository.finish(c, "demo-alice", reclaimed, result);
        assertThat(codec.node(codec.write(repository.replay(c, "demo-alice", "recover", hash))))
                .isEqualTo(codec.node(codec.write(complete)));
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_turn WHERE chat_id=?", Integer.class, c))
                .isEqualTo(1);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_message WHERE chat_id=?",
                                Integer.class,
                                c))
                .isEqualTo(3);
    }

    @Test
    void strictIngressRejectsCoercionAndUnknownFieldsBeforeCreatingATurn() throws Exception {
        String chat = open("demo-alice");
        for (String body :
                new String[] {
                    "{\"client_msg_id\":\"bad\",\"type\":\"TEXT\",\"text\":500}",
                    "{\"client_msg_id\":\"bad\",\"type\":0,\"text\":\"500k\"}",
                    "{\"client_msg_id\":\"bad\",\"type\":\"TEXT\",\"text\":\"500k\",\"unknown\":true}",
                    "{\"client_msg_id\":\"bad\",\"type\":\"ACTION\",\"action\":{\"draft_id\":\"d\",\"version\":1.5,\"option_ref\":\"r\"}}",
                    "{\"client_msg_id\":\"bad\",\"type\":\"ACTION\",\"action\":{\"type\":\"EDIT_DRAFT\",\"draft_id\":\"d\",\"version\":1,\"changes\":{\"amount\":\"500\"}}}"
                }) {
            mvc.perform(
                            post("/sami/v1/chats/" + chat + "/messages")
                                    .header("Authorization", "Bearer demo-alice")
                                    .contentType("application/json")
                                    .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(
                                        "{\"client_msg_id\":\"bad-image\",\"type\":\"IMAGE\",\"image\":{\"media_type\":1,\"data_base64\":\"a\"}}"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE"));
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_turn WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isZero();
    }

    @Test
    void failedTurnCannotBeReclaimedOrCreateDuplicateMessages() throws Exception {
        String chat = open("demo-alice");
        Map<String, Object> payload =
                Map.of("client_msg_id", "failed", "type", "TEXT", "text", "500k");
        ChatRepository.Started started =
                repository.start(
                        chat,
                        "demo-alice",
                        json.convertValue(payload, vn.sacompay.chat.api.dto.MessageRequest.class),
                        CanonicalPayload.hash(json.valueToTree(payload), codec.mapper));
        jdbc.update(
                "UPDATE chat_turn SET state='FAILED',deadline=0 WHERE turn_id=?", started.turn());
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(json.writeValueAsString(payload)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TURN_FAILED"));
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_turn WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isEqualTo(1);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_message WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isEqualTo(2);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT state FROM chat_turn WHERE turn_id=?",
                                String.class,
                                started.turn()))
                .isEqualTo("FAILED");
    }

    @Test
    void completionAndReclaimRejectAReplacementDraftWithTheSameVersion() throws Exception {
        String chat = open("demo-alice");
        JsonNode first = send(chat, "first", "Chuyển mẹ tiền chợ");
        Map<String, Object> payload =
                Map.of("client_msg_id", "stale-worker", "type", "TEXT", "text", "500k");
        String hash = CanonicalPayload.hash(json.valueToTree(payload), codec.mapper);
        ChatRepository.Started started =
                repository.start(
                        chat,
                        "demo-alice",
                        json.convertValue(payload, vn.sacompay.chat.api.dto.MessageRequest.class),
                        hash);
        TransferDraft replacement = processor.newDraft().withVersion(1);
        String replacementId = replacement.draftId();

        jdbc.update(
                "INSERT INTO transfer_draft(draft_id,version,chat_id,body_json) VALUES (?,?,?,?)",
                replacementId,
                1,
                chat,
                codec.write(replacement));
        jdbc.update(
                "UPDATE chat_session SET current_draft_id=? WHERE chat_id=?", replacementId, chat);
        var result = processor.render((TransferDraft) started.draft(), new ArrayList<>());
        assertThatThrownBy(() -> repository.finish(chat, "demo-alice", started, result))
                .isInstanceOf(ApiException.class);
        jdbc.update("UPDATE chat_turn SET deadline=0 WHERE turn_id=?", started.turn());
        assertThatThrownBy(
                        () ->
                                repository.start(
                                        chat,
                                        "demo-alice",
                                        json.convertValue(
                                                payload,
                                                vn.sacompay.chat.api.dto.MessageRequest.class),
                                        hash))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        error -> {
                            assertThat(error.status).isEqualTo(409);
                            assertThat(error.code).isEqualTo("TURN_OBSOLETE");
                        });
        assertThat(
                        jdbc.queryForObject(
                                "SELECT current_draft_id FROM chat_session WHERE chat_id=?",
                                String.class,
                                chat))
                .isEqualTo(replacementId);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT version FROM transfer_draft WHERE draft_id=?",
                                Integer.class,
                                draft(first).path("draft_id").asText()))
                .isEqualTo(1);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_message WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isEqualTo(4);
    }

    JsonNode image(String chat, String id, String file, String text) throws Exception {
        byte[] bytes =
                java.nio.file.Files.readAllBytes(
                        java.nio.file.Path.of("../contracts/fixtures/vietqr/" + file));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("client_msg_id", id);
        payload.put("type", "IMAGE");
        if (text != null) payload.put("text", text);
        payload.put(
                "image",
                Map.of(
                        "media_type",
                        "image/png",
                        "data_base64",
                        Base64.getEncoder().encodeToString(bytes)));
        return json.readTree(
                mvc.perform(
                                post("/sami/v1/chats/" + chat + "/messages")
                                        .header("Authorization", "Bearer demo-alice")
                                        .contentType("application/json")
                                        .content(json.writeValueAsString(payload)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
    }

    @Test
    void verifiedQrSurvivesAiFailureAndEncryptedTempIsRemoved() throws Exception {
        String c = open("demo-alice");
        JsonNode result = image(c, "qr", "vietqr-amount.png", "mock:http-error");
        assertThat(draft(result).path("target_account").asText()).isEqualTo("0123456789");
        assertThat(draft(result).path("amount").asLong()).isEqualTo(500000);
        assertThat(result.path("phase").asText()).isEqualTo("ENOUGH_INFO");
        try (var files = java.nio.file.Files.walk(java.nio.file.Path.of("target/test-images"))) {
            assertThat(files.filter(p -> p.toString().endsWith(".aes")).count()).isZero();
        }
        JsonNode history =
                json.readTree(
                        mvc.perform(
                                        get("/sami/v1/chats/" + c + "/messages")
                                                .header("Authorization", "Bearer demo-alice"))
                                .andReturn()
                                .getResponse()
                                .getContentAsString());
        assertThat(history.toString()).doesNotContain("data_base64");
    }

    @Test
    void qrMissingAmountAcceptsVerifiedCompanionTextAndConflictsRequireReview() throws Exception {
        String c = open("demo-alice");
        JsonNode first = image(c, "qr1", "vietqr-no-amount.png", null);
        assertThat(draft(first).path("amount").isNull()).isTrue();
        assertThat(draft(send(c, "fill", "500k")).path("amount").asLong()).isEqualTo(500000);
        String other = open("demo-alice");
        JsonNode text = image(other, "qr2", "vietqr-no-amount.png", "500k");
        assertThat(draft(text).path("amount").asLong()).isEqualTo(500000);
        JsonNode conflict = image(other, "conflict", "vietqr-amount.png", "600k");
        assertThat(draft(conflict).path("amount").isNull()).isTrue();
        assertThat(conflict.path("phase").asText()).isEqualTo("NEED_INFO");
    }

    @Test
    void repeatedImageFailuresDisableImagesButKeepTextAndReplayAvailable() throws Exception {
        String chat = open("demo-alice");
        image(chat, "bad-1", "unrelated-qr.png", null);
        image(chat, "bad-2", "unrelated-qr.png", null);
        JsonNode third = image(chat, "bad-3", "unrelated-qr.png", null);
        assertThat(third.path("image_enabled").asBoolean(true)).isFalse();
        assertThat(image(chat, "bad-3", "unrelated-qr.png", null)).isEqualTo(third);
        var payload =
                Map.of(
                        "client_msg_id",
                        "new-image",
                        "type",
                        "IMAGE",
                        "image",
                        Map.of(
                                "media_type",
                                "image/png",
                                "data_base64",
                                Base64.getEncoder()
                                        .encodeToString(
                                                java.nio.file.Files.readAllBytes(
                                                        java.nio.file.Path.of(
                                                                "../contracts/fixtures/vietqr/unrelated-qr.png")))));
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(json.writeValueAsString(payload)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IMAGE_DISABLED"));
        assertThat(send(chat, "text-still-works", "VCB STK 0123456789 500k").path("phase").asText())
                .isEqualTo("ENOUGH_INFO");
    }
}
