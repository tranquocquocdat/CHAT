package vn.sacompay.chat.transfer;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import tools.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:chat-api;MODE=Oracle;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
            "chat.fixture-dataset=legacy",
            "chat.ai.provider=azure"
        })
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ChatApiTest {
    static final ObjectMapper JSON = new ObjectMapper();
    static final AtomicInteger calls = new AtomicInteger();
    static final AtomicReference<JsonNode> sent = new AtomicReference<>();
    static final CountDownLatch slowEntered = new CountDownLatch(1);
    static final CountDownLatch slowRelease = new CountDownLatch(1);
    static final ExecutorService aiWorkers = Executors.newVirtualThreadPerTaskExecutor();
    static final HttpServer ai;

    static {
        try {
            ai = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            ai.createContext(
                    "/internal/ai/v1/understand",
                    exchange -> {
                        try {
                            calls.incrementAndGet();
                            JsonNode request = JSON.readTree(exchange.getRequestBody());
                            sent.set(request);
                            String text = request.path("message").path("text").asText("");
                            if (text.equals("slow")) {
                                slowEntered.countDown();
                                slowRelease.await(5, TimeUnit.SECONDS);
                            }
                            if (text.equals("error")) {
                                exchange.sendResponseHeaders(503, -1);
                                return;
                            }
                            Map<String, Object> fields = new LinkedHashMap<>();
                            if (text.contains("VCB")) fields.put("bank", candidate("VCB", "VCB"));
                            if (text.contains("0123456789"))
                                fields.put("account_no", candidate("0123456789", "0123456789"));
                            if (text.contains("500k"))
                                fields.put("amount", candidate(500000, "500k"));
                            if (text.contains("tien cho"))
                                fields.put("reference", candidate("tien cho", "tien cho"));
                            Map<String, Object> response = new LinkedHashMap<>();
                            response.put("schema_version", 1);
                            response.put("request_id", request.path("request_id").asText());
                            response.put(
                                    "intent",
                                    text.equals("hello") ? "unknown" : "transfer.domestic");
                            response.put(
                                    "relation",
                                    request.path("task_state").isNull() ? "new" : "continue");
                            response.put("change_type", text.equals("cancel") ? "cancel" : "fill");
                            response.put("language", "vi");
                            response.put("fields", fields);
                            response.put("meta", Map.of("prompt_version", "test.compact"));
                            if (request.path("message").hasNonNull("image"))
                                response.put(
                                        "image",
                                        Map.of(
                                                "status",
                                                "OK",
                                                "qr_status",
                                                "qr_decoded",
                                                "qr_transfer",
                                                Map.of(
                                                        "bank_bin",
                                                        "970436",
                                                        "account_no",
                                                        "0123456789",
                                                        "amount",
                                                        500000,
                                                        "reference",
                                                        "tien cho")));
                            byte[] bytes = JSON.writeValueAsBytes(response);
                            exchange.getResponseHeaders().set("Content-Type", "application/json");
                            exchange.sendResponseHeaders(200, bytes.length);
                            exchange.getResponseBody().write(bytes);
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                        } finally {
                            exchange.close();
                        }
                    });
            ai.setExecutor(aiWorkers);
            ai.start();
        } catch (Exception error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    static List<Map<String, Object>> candidate(Object value, String evidence) {
        return List.of(Map.of("value", value, "evidence", evidence, "from", "text"));
    }

    @DynamicPropertySource
    static void aiProperties(DynamicPropertyRegistry props) {
        props.add("chat.ai.azure.base-url", () -> "http://127.0.0.1:" + ai.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        ai.stop(0);
        aiWorkers.shutdownNow();
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    JsonNode openResponse() throws Exception {
        return json.readTree(
                mvc.perform(post("/sami/v1/chats").header("Authorization", "Bearer demo-alice"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
    }

    String open() throws Exception {
        return openResponse().path("chat_id").asText();
    }

    Map<String, Object> text(String id, String value) {
        return Map.of("client_msg_id", id, "type", "TEXT", "text", value);
    }

    JsonNode send(String chat, Object payload) throws Exception {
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

    JsonNode history(String chat, String cursor) throws Exception {
        var request =
                get("/sami/v1/chats/" + chat + "/messages")
                        .param("limit", "2")
                        .header("Authorization", "Bearer demo-alice");
        if (cursor != null) request.param("before", cursor);
        return json.readTree(
                mvc.perform(request)
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
    }

    JsonNode sami(JsonNode response) {
        return response.path("messages").get(1);
    }

    JsonNode draft(JsonNode response) {
        return sami(response).path("draft");
    }

    Map<String, Object> edit(String id, JsonNode draft, Map<String, Object> changes) {
        return Map.of(
                "client_msg_id",
                id,
                "type",
                "ACTION",
                "action",
                Map.of(
                        "draft_id",
                        draft.path("draft_id").asText(),
                        "version",
                        draft.path("version").asInt(),
                        "changes",
                        changes));
    }

    @Test
    void openingAndTwoTextTurnsUseCompactSnapshotsAndRetryExactlyOnce() throws Exception {
        JsonNode opening = openResponse();
        assertThat(opening.size()).isEqualTo(3);
        assertThat(opening.has("phase")).isFalse();
        JsonNode greeting = opening.path("messages").get(0);
        assertThat(greeting.path("sequence").asInt()).isEqualTo(1);
        assertThat(greeting.has("draft")).isTrue();
        assertThat(greeting.path("draft").isNull()).isTrue();
        String chat = opening.path("chat_id").asText();
        int before = calls.get();
        JsonNode first = send(chat, text("first", "Chuyen VCB STK 0123456789 tien cho"));
        JsonNode initial = draft(first);
        assertThat(initial.path("task_type").asText()).isEqualTo("transfer.domestic");
        assertThat(initial.path("target_account").asText()).isEqualTo("0123456789");
        assertThat(initial.path("missing_fields"))
                .contains(json.getNodeFactory().textNode("amount"));
        Map<String, Object> payload = text("second", "500k");
        JsonNode complete = send(chat, payload);
        JsonNode ready = draft(complete);
        assertThat(complete.size()).isEqualTo(2);
        assertThat(complete.path("messages").size()).isEqualTo(2);
        assertThat(complete.path("messages").get(0).path("client_msg_id").asText())
                .isEqualTo("second");
        assertThat(ready.path("draft_id")).isEqualTo(initial.path("draft_id"));
        assertThat(ready.path("version").asInt()).isEqualTo(2);
        assertThat(ready.path("amount").asLong()).isEqualTo(500000);
        assertThat(ready.path("beneficiary_name").asText()).isEqualTo("NGUYEN THI LAN");
        assertThat(ready.path("status").asText()).isEqualTo("PENDING_CONFIRM");
        assertThat(send(chat, payload)).isEqualTo(complete);
        assertThat(calls.get() - before).isEqualTo(2);
        assertThat(history(chat, null).path("items")).isEqualTo(complete.path("messages"));
        assertThat(complete.toString())
                .doesNotContain("blocks", "active_draft", "turn_id", "phase", "image_enabled");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_turn WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isEqualTo(2);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_message WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isEqualTo(5);
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(json.writeValueAsString(text("second", "different"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
    }

    @Test
    void generatedRequestBindingDoesNotEraseRawPresenceForIdempotency() throws Exception {
        String chat = open();
        var payload = text("raw-presence", "VCB STK 0123456789 500k");
        var original = send(chat, payload);
        var changed = new java.util.HashMap<String, Object>(payload);
        changed.put("language", null);
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(json.writeValueAsString(changed)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
        assertThat(send(chat, payload)).isEqualTo(original);
    }

    @Test
    void oversizedTextKeepsTheChatErrorEnvelopeAndCreatesNoTurn() throws Exception {
        String chat = open();
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(
                                        json.writeValueAsString(text("too-long", "a".repeat(501)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.retryable").value(false));
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_turn WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isZero();
    }

    @Test
    void generatedImageBindingPreservesUnsupportedAndEmptyImageErrors() throws Exception {
        String chat = open();
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(
                                        "{\"client_msg_id\":\"gif\",\"type\":\"IMAGE\",\"image\":{\"media_type\":\"image/gif\",\"data_base64\":\"AA==\"}}"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE"));
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(
                                        "{\"client_msg_id\":\"empty\",\"type\":\"IMAGE\",\"image\":{\"media_type\":\"image/png\",\"data_base64\":\"\"}}"))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("IMAGE_TOO_LARGE"));
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_turn WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isZero();
    }

    @Test
    void formEditsAreLocalVersionedAndRejectStaleOrWrongTaskChanges() throws Exception {
        String chat = open();
        JsonNode original = draft(send(chat, text("initial", "VCB STK 0123456789 500k")));
        int before = calls.get();
        var edit = edit("edit", original, Map.of("amount", 600000));
        JsonNode updated = send(chat, edit);
        assertThat(draft(updated).path("amount").asLong()).isEqualTo(600000);
        assertThat(draft(updated).path("version").asInt())
                .isEqualTo(original.path("version").asInt() + 1);
        assertThat(send(chat, edit)).isEqualTo(updated);
        assertThat(calls.get()).isEqualTo(before);
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(
                                        json.writeValueAsString(
                                                edit("stale", original, Map.of("amount", 700000)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_DRAFT"));
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(
                                        json.writeValueAsString(
                                                edit(
                                                        "wrong-task",
                                                        draft(updated),
                                                        Map.of("phone_number", "0981234567")))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aiFailureRetainsCurrentSnapshotAndCancellationExplicitlyClearsIt() throws Exception {
        String chat = open();
        JsonNode original = draft(send(chat, text("initial", "VCB STK 0123456789 500k")));
        JsonNode failed = send(chat, text("failure", "error"));
        assertThat(draft(failed)).isEqualTo(original);
        assertThat(sami(failed).path("text").asText()).isNotBlank();
        assertThat(send(chat, text("failure", "error"))).isEqualTo(failed);
        JsonNode cancelled = send(chat, text("cancel", "cancel"));
        assertThat(sami(cancelled).has("draft")).isTrue();
        assertThat(draft(cancelled).isNull()).isTrue();
        assertThat(send(chat, text("cancel", "cancel"))).isEqualTo(cancelled);
        assertThat(history(chat, null).path("items").get(1).path("draft").isNull()).isTrue();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT current_draft_id FROM chat_session WHERE chat_id=?",
                                String.class,
                                chat))
                .isNull();
    }

    @Test
    void sequenceCursorSurvivesTimestampTiesAndNewMessagesBetweenPages() throws Exception {
        String chat = open();
        send(chat, text("first", "VCB STK 0123456789"));
        send(chat, text("second", "500k"));
        jdbc.update("UPDATE chat_message SET created_at=123 WHERE chat_id=?", chat);
        JsonNode newest = history(chat, null);
        assertThat(newest.path("has_more").asBoolean()).isTrue();
        assertThat(newest.path("items").get(0).path("sequence").asInt()).isEqualTo(4);
        send(chat, text("new", "hello"));
        JsonNode older = history(chat, newest.path("next_cursor").asText());
        JsonNode oldest = history(chat, older.path("next_cursor").asText());
        assertThat(older.path("items").get(0).path("sequence").asInt()).isEqualTo(2);
        assertThat(older.path("items").get(1).path("sequence").asInt()).isEqualTo(3);
        assertThat(oldest.path("items").size()).isEqualTo(1);
        assertThat(oldest.path("items").get(0).path("sequence").asInt()).isEqualTo(1);
        assertThat(oldest.path("has_more").asBoolean()).isFalse();
        assertThat(oldest.path("next_cursor").isNull()).isTrue();
        String other = open();
        mvc.perform(
                        get("/sami/v1/chats/" + other + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .param("before", newest.path("next_cursor").asText()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURSOR"));
        mvc.perform(
                        get("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .param("before", "!invalid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void everyEndpointChecksOwnershipAndClosurePreventsLaterReadsAndWrites() throws Exception {
        String chat = open();
        mvc.perform(get("/sami/v1/chats/" + chat + "/messages"))
                .andExpect(status().isUnauthorized());
        mvc.perform(
                        get("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-bob"))
                .andExpect(status().isNotFound());
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-bob")
                                .contentType("application/json")
                                .content(json.writeValueAsString(text("foreign", "hello"))))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/sami/v1/chats/" + chat).header("Authorization", "Bearer demo-bob"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/sami/v1/chats/" + chat).header("Authorization", "Bearer demo-alice"))
                .andExpect(status().isNoContent());
        mvc.perform(
                        get("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-alice"))
                .andExpect(status().isNotFound());
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer demo-alice")
                                .contentType("application/json")
                                .content(json.writeValueAsString(text("closed", "hello"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void pendingTurnBlocksOtherTurnsAndClosedSessionFencesTheSlowWorker() throws Exception {
        String chat = open();
        try (var worker = Executors.newSingleThreadExecutor()) {
            Future<Integer> pending =
                    worker.submit(
                            () ->
                                    mvc.perform(
                                                    post("/sami/v1/chats/" + chat + "/messages")
                                                            .header(
                                                                    "Authorization",
                                                                    "Bearer demo-alice")
                                                            .contentType("application/json")
                                                            .content(
                                                                    json.writeValueAsString(
                                                                            text("slow", "slow"))))
                                            .andReturn()
                                            .getResponse()
                                            .getStatus());
            try {
                assertThat(slowEntered.await(3, TimeUnit.SECONDS)).isTrue();
                mvc.perform(
                                post("/sami/v1/chats/" + chat + "/messages")
                                        .header("Authorization", "Bearer demo-alice")
                                        .contentType("application/json")
                                        .content(json.writeValueAsString(text("next", "500k"))))
                        .andExpect(status().isConflict())
                        .andExpect(jsonPath("$.code").value("TURN_IN_PROGRESS"));
                mvc.perform(
                                delete("/sami/v1/chats/" + chat)
                                        .header("Authorization", "Bearer demo-alice"))
                        .andExpect(status().isNoContent());
                slowRelease.countDown();
                assertThat(pending.get(5, TimeUnit.SECONDS)).isEqualTo(404);
                assertThat(
                                jdbc.queryForObject(
                                        "SELECT state FROM chat_turn WHERE chat_id=?",
                                        String.class,
                                        chat))
                        .isEqualTo("FAILED");
                assertThat(
                                jdbc.queryForObject(
                                        "SELECT COUNT(*) FROM chat_message WHERE chat_id=?",
                                        Integer.class,
                                        chat))
                        .isEqualTo(2);
            } finally {
                slowRelease.countDown();
            }
        }
    }

    @Test
    void acceptedImageCallsAiAndPersistsOnlyAttachmentMetadataAndReturnedDraft() throws Exception {
        String chat = open();
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        String base64 = Base64.getEncoder().encodeToString(bytes.toByteArray());
        int before = calls.get();
        JsonNode response =
                send(
                        chat,
                        Map.of(
                                "client_msg_id",
                                "image",
                                "type",
                                "IMAGE",
                                "image",
                                Map.of("media_type", "image/png", "data_base64", base64)));
        assertThat(calls.get() - before).isEqualTo(1);
        assertThat(sent.get().path("message").path("image").path("data_base64").asText())
                .isEqualTo(base64);
        assertThat(response.path("messages").get(0).path("attachment").path("media_type").asText())
                .isEqualTo("image/png");
        assertThat(draft(response).path("target_account").asText()).isEqualTo("0123456789");
        assertThat(draft(response).path("amount").asLong()).isEqualTo(500000);
        assertThat(history(chat, null).toString()).doesNotContain(base64, "data_base64");
    }

    @Test
    void retiredSelectionActionsAndInvalidWireTypesCreateNoTurn() throws Exception {
        String chat = open();
        for (String body :
                List.of(
                        "{\"client_msg_id\":\"bad\",\"type\":\"TEXT\",\"text\":500}",
                        "{\"client_msg_id\":\"bad\",\"type\":\"TEXT\",\"text\":\"hello\",\"unknown\":true}",
                        "{\"client_msg_id\":\"bad\",\"type\":\"ACTION\",\"action\":{\"draft_id\":\"d\",\"version\":1,\"option_ref\":\"r\"}}",
                        "{\"client_msg_id\":\"bad\",\"type\":\"ACTION\",\"action\":{\"draft_id\":\"d\",\"version\":1,\"changes\":{\"amount\":\"500\"}}}"))
            mvc.perform(
                            post("/sami/v1/chats/" + chat + "/messages")
                                    .header("Authorization", "Bearer demo-alice")
                                    .contentType("application/json")
                                    .content(body))
                    .andExpect(status().isBadRequest());
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_turn WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isZero();
    }
}
