package io.marketplace.services.chat.feature.transfer;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.sun.net.httpserver.HttpServer;

import io.marketplace.services.chat.client.storage.ImageStorageClient;
import io.marketplace.services.chat.client.transaction.TransactionResultClient;
import io.marketplace.services.chat.config.ChatConfiguration;
import io.marketplace.services.chat.config.ImageStorageProperties;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import tools.jackson.databind.*;
import tools.jackson.databind.JsonNode;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.*;

import javax.imageio.ImageIO;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:chat-api;MODE=Oracle;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
            "chat.fixture-dataset=legacy",
            "chat.ai.provider=azure",
            "chat.storage.enabled=true"
        })
@AutoConfigureMockMvc
@ActiveProfiles({"local", "h2"})
class ChatApiTest {
    @MockitoBean TransactionResultClient transactionResultClient;
    @MockitoSpyBean ImageStorageClient imageStorage;
    @MockitoSpyBean ChatConfiguration settings;
    @MockitoSpyBean ImageStorageProperties imageStorageProperties;
    static final CountDownLatch parallelAiEntered = new CountDownLatch(1);
    static final CountDownLatch parallelStoreEntered = new CountDownLatch(1);

    @Test
    void strictDecoderErrorsFollowLanguageHeaderEvenWhenBodyHasAnotherLanguage() throws Exception {
        String chat = open();
        for (String header : List.of("en-US", "vi-VN")) {
            boolean english = header.startsWith("en");
            List<String[]> cases =
                    List.of(
                            new String[] {
                                "null",
                                english
                                        ? "JSON must be a valid object."
                                        : "JSON phải là một object hợp lệ."
                            },
                            new String[] {
                                "{}",
                                english
                                        ? "Required information is missing."
                                        : "Thiếu thông tin bắt buộc."
                            },
                            new String[] {
                                "{\"type\":123,\"language\":\"" + (english ? "vi" : "en") + "\"}",
                                english
                                        ? "Invalid field data type."
                                        : "Thông tin không đúng kiểu dữ liệu."
                            },
                            new String[] {
                                "{\"type\":\"IMAGE\",\"clientMessageId\":\"c8939110-ee3d-4e03-a970-e40495ec8259\",\"image\":[]}",
                                english
                                        ? "Image must be a valid object."
                                        : "Ảnh phải là một object hợp lệ."
                            });
            for (String[] entry : cases) {
                mvc.perform(
                                post("/sami/v1/chats/" + chat + "/messages")
                                        .header("X-Test-CustomerId", "demo-alice")
                                        .header("X-LanguageCode", header)
                                        .contentType("application/json")
                                        .content(entry[0]))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.errors[0].code").value("013.S01.400.07"))
                        .andExpect(jsonPath("$.errors[0].message").value(entry[1]));
            }
        }
    }

    @Test
    void nullAndNonObjectPayloadsAreClientErrorsBeforeAnyTurnIsCreated() throws Exception {
        String chat = open();
        String draft = "00000000-0000-0000-0000-000000000001";
        for (String body : List.of("null", "[]", "")) {
            for (MockHttpServletRequestBuilder request :
                    List.of(
                            post("/sami/v1/chats/" + chat + "/messages"),
                            patch("/sami/v1/chats/" + chat + "/drafts/" + draft),
                            post("/sami/v1/chats/" + chat + "/drafts/" + draft + "/result"))) {
                mvc.perform(
                                request.header("X-Test-CustomerId", "demo-alice")
                                        .contentType("application/json")
                                        .content(body))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.errors[0].code").value("013.S01.400.07"));
            }
        }
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_turn WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isZero();
    }

    static final ObjectMapper JSON = new ObjectMapper();
    @TempDir static Path imageDirectory;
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
                            String text = request.path("message").path("text").asString("");
                            if (text.equals("parallel-image")) {
                                parallelAiEntered.countDown();
                                if (!parallelStoreEntered.await(5, TimeUnit.SECONDS)) {
                                    throw new IllegalStateException("Storage not concurrent");
                                }
                            }
                            if (text.equals("slow")) {
                                slowEntered.countDown();
                                slowRelease.await(5, TimeUnit.SECONDS);
                            }
                            if (text.equals("error")) {
                                exchange.sendResponseHeaders(503, -1);
                                return;
                            }
                            Map<String, Object> fields = new LinkedHashMap<>();
                            if (text.contains("VCB")) {
                                fields.put("bank", candidate("VCB", "VCB"));
                            }
                            if (text.contains("0123456789")) {
                                fields.put("account_no", candidate("0123456789", "0123456789"));
                            }
                            if (text.contains("500k")) {
                                fields.put("amount", candidate(500000, "500k"));
                            }
                            if (text.contains("tien cho")) {
                                fields.put("reference", candidate("tien cho", "tien cho"));
                            }
                            Map<String, Object> response = new LinkedHashMap<>();
                            response.put("schema_version", 1);
                            response.put("request_id", request.path("request_id").asString());
                            response.put(
                                    "intent",
                                    text.equals("hello") ? "unknown" : "transfer.domestic");
                            response.put(
                                    "relation",
                                    request.path("task_state").isNull() ? "new" : "continue");
                            response.put("change_type", text.equals("cancel") ? "cancel" : "fill");
                            response.put("language", "vi");
                            response.put("fields", fields);
                            if (text.contains("VCB")
                                    || request.path("message").hasNonNull("image")) {
                                response.put(
                                        "bank_resolutions",
                                        List.of(
                                                Map.of(
                                                        "bankCode",
                                                        "970436",
                                                        "status",
                                                        "resolved",
                                                        "account_no",
                                                        "0123456789",
                                                        "directory_version",
                                                        1)));
                            }
                            response.put("meta", Map.of("prompt_version", "test.compact"));
                            if (request.path("message").hasNonNull("image")) {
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
                            }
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
        props.add("chat.storage.directory", () -> imageDirectory.toString());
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
                mvc.perform(post("/sami/v1/chats").header("X-Test-CustomerId", "demo-alice"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
    }

    String open() throws Exception {
        return openResponse().path("chatId").asString();
    }

    @Test
    void greetingUsesLanguageHeaderInsteadOfAcceptLanguageOrSystemLocale() throws Exception {
        for (String language : List.of("vi", "vi-VN", "en", "en-US")) {
            boolean vietnamese = language.startsWith("vi");
            MockHttpServletResponse result =
                    mvc.perform(
                                    post("/sami/v1/chats")
                                            .header("X-Test-CustomerId", "demo-alice")
                                            .header("X-LanguageCode", language)
                                            .header(
                                                    "Accept-Language",
                                                    vietnamese ? "en-US" : "vi-VN"))
                            .andExpect(status().isCreated())
                            .andReturn()
                            .getResponse();
            JsonNode body = json.readTree(result.getContentAsString());
            String welcome = body.path("messages").get(0).path("text").asString();
            assertThat(welcome)
                    .startsWith(vietnamese ? "Xin chào!" : "Hello!")
                    .doesNotContain(vietnamese ? "Hello!" : "Xin chào!");
            MockHttpServletResponse history =
                    mvc.perform(
                                    get("/sami/v1/chats/"
                                                    + body.path("chatId").asString()
                                                    + "/messages")
                                            .header("X-Test-CustomerId", "demo-alice")
                                            .header("X-LanguageCode", vietnamese ? "en" : "vi"))
                            .andExpect(status().isOk())
                            .andReturn()
                            .getResponse();
            assertThat(
                            json.readTree(history.getContentAsString())
                                    .path("items")
                                    .get(0)
                                    .path("text")
                                    .asString())
                    .isEqualTo(welcome);
        }
    }

    @Test
    void greetingDefaultsToVietnameseWhenLanguageHeaderIsAbsent() throws Exception {
        MockHttpServletResponse response =
                mvc.perform(
                                post("/sami/v1/chats")
                                        .header("X-Test-CustomerId", "demo-alice")
                                        .header("Accept-Language", "en-US"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse();
        assertThat(
                        json.readTree(response.getContentAsString())
                                .path("messages")
                                .get(0)
                                .path("text")
                                .asString())
                .startsWith("Xin chào!")
                .doesNotContain("Hello!");
    }

    Map<String, Object> text(String id, String value) {
        return Map.of("clientMessageId", clientId(id), "type", "TEXT", "text", value);
    }

    @Test
    void rejectsNonUuidClientIdsBeforeCallingAi() throws Exception {
        String chat = open();
        int before = calls.get();
        for (String id : List.of("abc", "65edf0d200a0460687f9b2bbe8b8edcf", "1-1-1-1-1")) {
            mvc.perform(
                            post("/sami/v1/chats/" + chat + "/messages")
                                    .header("X-Test-CustomerId", "demo-alice")
                                    .contentType("application/json")
                                    .content(
                                            json.writeValueAsString(
                                                    Map.of(
                                                            "clientMessageId",
                                                            id,
                                                            "type",
                                                            "TEXT",
                                                            "text",
                                                            "hello"))))
                    .andExpect(status().isBadRequest());
        }
        assertThat(calls.get()).isEqualTo(before);
    }

    String clientId(String label) {
        return UUID.nameUUIDFromBytes(label.getBytes(StandardCharsets.UTF_8)).toString();
    }

    JsonNode send(String chat, Object payload) throws Exception {
        return json.readTree(
                mvc.perform(
                                (payload instanceof Map<?, ?> map && map.containsKey("requestId")
                                                ? patch(
                                                        "/sami/v1/chats/"
                                                                + chat
                                                                + "/drafts/"
                                                                + editDraftId)
                                                : post("/sami/v1/chats/" + chat + "/messages"))
                                        .header("X-Test-CustomerId", "demo-alice")
                                        .contentType("application/json")
                                        .content(json.writeValueAsString(payload)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
    }

    JsonNode history(String chat, String cursor) throws Exception {
        MockHttpServletRequestBuilder request =
                get("/sami/v1/chats/" + chat + "/messages")
                        .param("limit", "2")
                        .header("X-Test-CustomerId", "demo-alice");
        if (cursor != null) {
            request.param("before", cursor);
        }
        return json.readTree(
                mvc.perform(request)
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
    }

    JsonNode sami(JsonNode response) {
        return response.path("messages").get(response.path("messages").size() - 1);
    }

    JsonNode draft(JsonNode response) {
        return sami(response).path("draft");
    }

    private String editDraftId;

    Map<String, Object> edit(String id, JsonNode draft, Map<String, Object> changes) {
        editDraftId = draft.path("draftId").asString();
        return Map.of(
                "requestId",
                clientId(id),
                "version",
                draft.path("version").asInt(),
                "changes",
                changes);
    }

    @Test
    void openingAndTwoTextTurnsUseCompactSnapshotsAndRetryExactlyOnce() throws Exception {
        JsonNode opening = openResponse();
        assertThat(opening.size()).isEqualTo(3);
        assertThat(opening.has("phase")).isFalse();
        JsonNode greeting = opening.path("messages").get(0);
        assertThat(greeting.has("sequence")).isFalse();
        assertThat(greeting.has("draft")).isTrue();
        assertThat(greeting.path("draft").isNull()).isTrue();
        String chat = opening.path("chatId").asString();
        int before = calls.get();
        JsonNode first = send(chat, text("first", "Chuyen VCB STK 0123456789 tien cho"));
        JsonNode initial = draft(first);
        assertThat(initial.path("taskType").asString()).isEqualTo("transfer.domestic");
        assertThat(initial.path("targetAccount").asString()).isEqualTo("0123456789");
        assertThat(initial.path("missingFields"))
                .contains(json.getNodeFactory().stringNode("amount"));
        Map<String, Object> payload = text("second", "500k");
        JsonNode complete = send(chat, payload);
        JsonNode ready = draft(complete);
        assertThat(complete.size()).isEqualTo(2);
        assertThat(complete.path("messages").size()).isEqualTo(2);
        assertThat(complete.path("messages").get(0).path("messageId").asString())
                .isEqualTo(clientId("second"));
        assertThat(complete.path("messages").get(0).has("clientMessageId")).isFalse();
        assertThat(ready.path("draftId")).isEqualTo(initial.path("draftId"));
        assertThat(ready.path("version").asInt()).isEqualTo(2);
        assertThat(ready.path("amount").asLong()).isEqualTo(500000);
        assertThat(ready.path("beneficiaryName").asString()).isEqualTo("NGUYEN THI LAN");
        assertThat(ready.path("status").asString()).isEqualTo("PENDING_CONFIRM");
        assertThat(send(chat, payload)).isEqualTo(complete);
        assertThat(calls.get() - before).isEqualTo(2);
        assertThat(imageDirectory.resolve(chat)).doesNotExist();
        Mockito.verifyNoInteractions(imageStorage);
        assertThat(history(chat, null).path("items")).isEqualTo(complete.path("messages"));
        assertThat(complete.toString())
                .doesNotContain("blocks", "active_draft", "turn_id", "phase", "imageEnabled");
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
                                .header("X-Test-CustomerId", "demo-alice")
                                .contentType("application/json")
                                .content(json.writeValueAsString(text("second", "different"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors[0].code").value("013.S01.409.01"));
    }

    @Test
    void generatedRequestBindingDoesNotEraseRawPresenceForIdempotency() throws Exception {
        String chat = open();
        Map<String, Object> payload = text("raw-presence", "VCB STK 0123456789 500k");
        JsonNode original = send(chat, payload);
        HashMap<String, Object> changed = new HashMap<String, Object>(payload);
        changed.put("language", null);
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("X-Test-CustomerId", "demo-alice")
                                .contentType("application/json")
                                .content(json.writeValueAsString(changed)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors[0].code").value("013.S01.409.01"));
        assertThat(send(chat, payload)).isEqualTo(original);
    }

    @Test
    void oversizedTextKeepsTheChatErrorEnvelopeAndCreatesNoTurn() throws Exception {
        String chat = open();
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("X-Test-CustomerId", "demo-alice")
                                .contentType("application/json")
                                .content(
                                        json.writeValueAsString(text("too-long", "a".repeat(501)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("013.S01.400.07"))
                .andExpect(jsonPath("$.errors[0].showMessage").value(true));
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_turn WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isZero();
    }

    @Test
    void generatedImageBindingPreservesUnsupportedAndEmptyImageErrors() throws Exception {
        String validationChat = open();
        for (String image :
                List.of(
                        "{}",
                        "{\"mediaType\":\"image/png\"}",
                        "{\"mediaType\":\"image/png\",\"dataBase64\":null}")) {
            mvc.perform(
                            post("/sami/v1/chats/" + validationChat + "/messages")
                                    .header("X-Test-CustomerId", "demo-alice")
                                    .contentType("application/json")
                                    .content(
                                            "{\"clientMessageId\":\"c8939110-ee3d-4e03-a970-e40495ec8259\",\"type\":\"IMAGE\",\"image\":"
                                                    + image
                                                    + "}"))
                    .andExpect(status().isUnsupportedMediaType())
                    .andExpect(jsonPath("$.errors[0].code").value("013.S01.415.02"));
        }
        String chat = open();
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("X-Test-CustomerId", "demo-alice")
                                .contentType("application/json")
                                .content(
                                        "{\"clientMessageId\":\"c8939110-ee3d-4e03-a970-e40495ec8259\",\"type\":\"IMAGE\",\"image\":{\"mediaType\":\"image/gif\",\"dataBase64\":\"AA==\"}}"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.errors[0].code").value("013.S01.415.02"));
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("X-Test-CustomerId", "demo-alice")
                                .contentType("application/json")
                                .content(
                                        "{\"clientMessageId\":\"65edf0d2-00a0-4606-87f9-b2bbe8b8edcf\",\"type\":\"IMAGE\",\"image\":{\"mediaType\":\"image/png\",\"dataBase64\":\"\"}}"))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.errors[0].code").value("013.S01.413.01"));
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
        Map<String, Object> edit = edit("edit", original, Map.of("amount", 600000));
        JsonNode updated = send(chat, edit);
        assertThat(draft(updated).path("amount").asLong()).isEqualTo(600000);
        assertThat(draft(updated).path("version").asInt())
                .isEqualTo(original.path("version").asInt() + 1);
        assertThat(send(chat, edit)).isEqualTo(updated);
        assertThat(calls.get()).isEqualTo(before);
        mvc.perform(
                        patch(
                                        "/sami/v1/chats/"
                                                + chat
                                                + "/drafts/"
                                                + original.path("draftId").asString())
                                .header("X-Test-CustomerId", "demo-alice")
                                .contentType("application/json")
                                .content(
                                        json.writeValueAsString(
                                                edit("stale", original, Map.of("amount", 700000)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors[0].code").value("013.S01.409.03"));
        mvc.perform(
                        patch(
                                        "/sami/v1/chats/"
                                                + chat
                                                + "/drafts/"
                                                + original.path("draftId").asString())
                                .header("X-Test-CustomerId", "demo-alice")
                                .contentType("application/json")
                                .content(
                                        json.writeValueAsString(
                                                edit(
                                                        "wrong-task",
                                                        draft(updated),
                                                        Map.of("phoneNumber", "0981234567")))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aiFailureRetainsCurrentSnapshotAndCancellationExplicitlyClearsIt() throws Exception {
        String chat = open();
        JsonNode original = draft(send(chat, text("initial", "VCB STK 0123456789 500k")));
        JsonNode failed = send(chat, text("failure", "error"));
        assertThat(draft(failed)).isEqualTo(original);
        assertThat(sami(failed).path("text").asString()).isNotBlank();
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
    void timestampCursorSurvivesTiesAndNewMessagesBetweenPages() throws Exception {
        String chat = open();
        send(chat, text("first", "VCB STK 0123456789"));
        send(chat, text("second", "500k"));
        jdbc.update("UPDATE chat_message SET created_at=0 WHERE chat_id=?", chat);
        List<String> expected =
                jdbc.queryForList(
                        "SELECT message_id FROM chat_message WHERE chat_id=? ORDER BY created_at,message_id",
                        String.class,
                        chat);
        JsonNode newest = history(chat, null);
        assertThat(newest.path("hasMore").asBoolean()).isTrue();
        assertThat(newest.path("items").get(0).has("sequence")).isFalse();
        send(chat, text("new", "hello"));
        JsonNode older = history(chat, newest.path("nextCursor").asString());
        JsonNode oldest = history(chat, older.path("nextCursor").asString());

        assertThat(oldest.path("items").size()).isEqualTo(1);
        ArrayList<String> actual = new ArrayList<String>();
        for (JsonNode page : List.of(oldest, older, newest)) {
            page.path("items").forEach(item -> actual.add(item.path("messageId").asString()));
        }
        assertThat(actual).containsExactlyElementsOf(expected);
        assertThat(oldest.path("hasMore").asBoolean()).isFalse();
        assertThat(oldest.path("nextCursor").isNull()).isTrue();
        String other = open();
        mvc.perform(
                        get("/sami/v1/chats/" + other + "/messages")
                                .header("X-Test-CustomerId", "demo-alice")
                                .param("before", newest.path("nextCursor").asString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("013.S01.400.08"));
        mvc.perform(
                        get("/sami/v1/chats/" + chat + "/messages")
                                .header("X-Test-CustomerId", "demo-alice")
                                .param("before", "!invalid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void everyEndpointChecksOwnershipAndClosurePreventsLaterReadsAndWrites() throws Exception {
        String chat = open();
        mvc.perform(get("/sami/v1/chats/" + chat + "/messages")).andExpect(status().isOk());
        mvc.perform(
                        get("/sami/v1/chats/" + chat + "/messages")
                                .header("X-Test-CustomerId", "demo-bob"))
                .andExpect(status().isNotFound());
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("X-Test-CustomerId", "demo-bob")
                                .contentType("application/json")
                                .content(json.writeValueAsString(text("foreign", "hello"))))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/sami/v1/chats/" + chat).header("X-Test-CustomerId", "demo-bob"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/sami/v1/chats/" + chat).header("X-Test-CustomerId", "demo-alice"))
                .andExpect(status().isNoContent());
        mvc.perform(
                        get("/sami/v1/chats/" + chat + "/messages")
                                .header("X-Test-CustomerId", "demo-alice"))
                .andExpect(status().isNotFound());
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("X-Test-CustomerId", "demo-alice")
                                .contentType("application/json")
                                .content(json.writeValueAsString(text("closed", "hello"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void pendingTurnBlocksOtherTurnsAndClosedSessionFencesTheSlowWorker() throws Exception {
        String chat = open();
        try (ExecutorService worker = Executors.newSingleThreadExecutor()) {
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
                                        .header("X-Test-CustomerId", "demo-alice")
                                        .contentType("application/json")
                                        .content(json.writeValueAsString(text("next", "500k"))))
                        .andExpect(status().isConflict())
                        .andExpect(jsonPath("$.errors[0].code").value("013.S01.409.02"));
                mvc.perform(
                                delete("/sami/v1/chats/" + chat)
                                        .header("X-Test-CustomerId", "demo-alice"))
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
    void disabledStorageStillSendsOriginalImageToAiAndReplaysWithoutUploading() throws Exception {
        Mockito.doReturn(false).when(imageStorageProperties).enabled();
        String chatId = open();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        String base64 = Base64.getEncoder().encodeToString(bytes.toByteArray());
        Map<String, Object> payload =
                Map.of(
                        "clientMessageId",
                        clientId("no-storage"),
                        "type",
                        "IMAGE",
                        "text",
                        "500k",
                        "image",
                        Map.of("mediaType", "image/png", "dataBase64", base64));
        int before = calls.get();
        JsonNode response = send(chatId, payload);
        assertThat(response.path("messages").get(0).path("attachment").has("url")).isFalse();
        assertThat(sent.get().path("message").path("image").path("data_base64").asString())
                .isEqualTo(base64);
        assertThat(draft(response).path("amount").asLong()).isEqualTo(500000);
        assertThat(send(chatId, payload)).isEqualTo(response);
        assertThat(calls.get() - before).isEqualTo(1);
        assertThat(history(chatId, null).toString()).doesNotContain(base64, "dataBase64");
        Mockito.verifyNoInteractions(imageStorage);
    }

    @Test
    void acceptedImageCallsAiAndPersistsOnlyAttachmentMetadataAndReturnedDraft() throws Exception {
        String chat = open();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        String base64 = Base64.getEncoder().encodeToString(bytes.toByteArray());
        int before = calls.get();
        Map<String, Object> payload =
                Map.of(
                        "clientMessageId",
                        clientId("image"),
                        "type",
                        "IMAGE",
                        "text",
                        "500k",
                        "image",
                        Map.of("mediaType", "image/png", "dataBase64", base64));
        JsonNode response = send(chat, payload);
        String imageUrl =
                response.path("messages").get(0).path("attachment").path("url").asString();
        assertThat(imageUrl)
                .isEqualTo("/sami/v1/chats/" + chat + "/messages/" + clientId("image") + "/image");
        mvc.perform(get(imageUrl).header("X-Test-CustomerId", "demo-alice"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(bytes.toByteArray()));
        mvc.perform(get(imageUrl).header("X-Test-CustomerId", "demo-bob"))
                .andExpect(status().isNotFound());
        mvc.perform(get(imageUrl)).andExpect(status().isOk());
        assertThat(calls.get() - before).isEqualTo(1);
        assertThat(sent.get().path("message").path("image").path("data_base64").asString())
                .isEqualTo(base64);
        assertThat(sent.get().path("message").path("text").asString()).isEqualTo("500k");
        Path stored = imageDirectory.resolve(chat).resolve(clientId("image") + ".png");
        assertThat(stored).hasBinaryContent(bytes.toByteArray());
        FileTime modified = Files.getLastModifiedTime(stored);
        assertThat(send(chat, payload)).isEqualTo(response);
        assertThat(Files.getLastModifiedTime(stored)).isEqualTo(modified);
        assertThat(calls.get() - before).isEqualTo(1);
        assertThat(response.path("messages").get(0).path("attachment").path("mediaType").asString())
                .isEqualTo("image/png");
        assertThat(draft(response).path("targetAccount").asString()).isEqualTo("0123456789");
        assertThat(draft(response).path("amount").asLong()).isEqualTo(500000);
        assertThat(history(chat, null).toString()).doesNotContain(base64, "dataBase64");
        assertThat(
                        history(chat, null)
                                .path("items")
                                .get(0)
                                .path("attachment")
                                .path("url")
                                .asString())
                .isEqualTo(imageUrl);
        assertThat(
                        jdbc.queryForList(
                                "SELECT body_json FROM chat_message WHERE chat_id=?",
                                String.class,
                                chat))
                .allSatisfy(
                        body ->
                                assertThat(body)
                                        .doesNotContain(
                                                base64, "dataBase64", imageDirectory.toString()));
    }

    @Test
    void onlyImageRunsStorageConcurrentlyWithAiAndKeepsHeaderLanguage() throws Exception {
        String chat = open(), id = clientId("parallel-image");
        Mockito.doAnswer(
                        call -> {
                            parallelStoreEntered.countDown();
                            if (!parallelAiEntered.await(5, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("AI not concurrent");
                            }
                            assertThat(
                                            TransactionSynchronizationManager
                                                    .isActualTransactionActive())
                                    .isFalse();
                            return call.callRealMethod();
                        })
                .when(imageStorage)
                .store(
                        ArgumentMatchers.eq(chat),
                        ArgumentMatchers.eq(id),
                        ArgumentMatchers.anyString(),
                        ArgumentMatchers.any(byte[].class));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        Map<String, Object> payload =
                Map.of(
                        "clientMessageId",
                        id,
                        "type",
                        "IMAGE",
                        "text",
                        "parallel-image",
                        "image",
                        Map.of(
                                "mediaType",
                                "image/png",
                                "dataBase64",
                                Base64.getEncoder().encodeToString(bytes.toByteArray())));
        MockHttpServletResponse result =
                mvc.perform(
                                post("/sami/v1/chats/" + chat + "/messages")
                                        .header("X-Test-CustomerId", "demo-alice")
                                        .header("X-LanguageCode", "en")
                                        .contentType("application/json")
                                        .content(json.writeValueAsString(payload)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse();
        assertThat(
                        json.readTree(result.getContentAsString())
                                .path("messages")
                                .get(0)
                                .path("attachment")
                                .path("url")
                                .asString())
                .isNotBlank();
        assertThat(sent.get().path("language").asString()).isEqualTo("en");
        assertThat(parallelAiEntered.getCount()).isZero();
        assertThat(parallelStoreEntered.getCount()).isZero();
    }

    @Test
    void storageTimeoutFinishesWithinTurnAndLateUploadCannotChangeReplay() throws Exception {
        Mockito.doReturn(50L).when(settings).imageStorageTimeoutMs();
        String chat = open(), id = clientId("upload-timeout");
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        Mockito.doAnswer(
                        call -> {
                            release.await(2, TimeUnit.SECONDS);
                            try {
                                return call.callRealMethod();
                            } finally {
                                finished.countDown();
                            }
                        })
                .when(imageStorage)
                .store(
                        ArgumentMatchers.eq(chat),
                        ArgumentMatchers.eq(id),
                        ArgumentMatchers.anyString(),
                        ArgumentMatchers.any(byte[].class));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        Map<String, Object> payload =
                Map.of(
                        "clientMessageId",
                        id,
                        "type",
                        "IMAGE",
                        "image",
                        Map.of(
                                "mediaType",
                                "image/png",
                                "dataBase64",
                                Base64.getEncoder().encodeToString(bytes.toByteArray())));
        try {
            int before = calls.get();
            JsonNode result = send(chat, payload);
            assertThat(result.path("messages").get(0).path("attachment").has("url")).isFalse();
            assertThat(send(chat, payload)).isEqualTo(result);
            release.countDown();
            assertThat(finished.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(send(chat, payload)).isEqualTo(result);
            assertThat(history(chat, null).path("items").get(0).path("attachment").has("url"))
                    .isFalse();
            assertThat(calls.get() - before).isEqualTo(1);
        } finally {
            release.countDown();
        }
    }

    @Test
    void rejectedImageRequestsDoNotCreateFilesOrCallAi() throws Exception {
        String chat = open();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        Map<String, Object> payload =
                Map.of(
                        "clientMessageId",
                        clientId("foreign-image"),
                        "type",
                        "IMAGE",
                        "image",
                        Map.of(
                                "mediaType",
                                "image/png",
                                "dataBase64",
                                Base64.getEncoder().encodeToString(bytes.toByteArray())));
        int before = calls.get();
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("X-Test-CustomerId", "demo-bob")
                                .contentType("application/json")
                                .content(json.writeValueAsString(payload)))
                .andExpect(status().isNotFound());
        mvc.perform(
                        post("/sami/v1/chats/" + chat + "/messages")
                                .header("X-Test-CustomerId", "demo-alice")
                                .contentType("application/json")
                                .content(
                                        json.writeValueAsString(
                                                Map.of(
                                                        "clientMessageId",
                                                        clientId("invalid-image"),
                                                        "type",
                                                        "IMAGE",
                                                        "image",
                                                        Map.of(
                                                                "mediaType",
                                                                "image/png",
                                                                "dataBase64",
                                                                "invalid-base64")))))
                .andExpect(status().isBadRequest());
        assertThat(imageDirectory.resolve(chat)).doesNotExist();
        assertThat(calls.get()).isEqualTo(before);
    }

    @Test
    void imageIsKeptOnDiskWhenAiFails() throws Exception {
        String chat = open();
        JsonNode initial = draft(send(chat, text("before-image-error", "VCB STK 0123456789 500k")));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        Map<String, Object> payload =
                Map.of(
                        "clientMessageId",
                        clientId("ai-image-error"),
                        "type",
                        "IMAGE",
                        "text",
                        "error",
                        "image",
                        Map.of(
                                "mediaType",
                                "image/png",
                                "dataBase64",
                                Base64.getEncoder().encodeToString(bytes.toByteArray())));
        int before = calls.get();
        JsonNode failed = send(chat, payload);
        assertThat(draft(failed)).isEqualTo(initial);
        assertThat(imageDirectory.resolve(chat).resolve(clientId("ai-image-error") + ".png"))
                .hasBinaryContent(bytes.toByteArray());
        assertThat(send(chat, payload)).isEqualTo(failed);
        assertThat(calls.get() - before).isEqualTo(1);
    }

    @Test
    void diskFailureDiscardsAiChangesAndReplaysWithoutImageUrl() throws Exception {
        String chat = open();
        JsonNode initial = draft(send(chat, text("before-disk-error", "VCB STK 0123456789 500k")));
        Files.writeString(imageDirectory.resolve(chat), "directory-blocked");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        Map<String, Object> payload =
                Map.of(
                        "clientMessageId",
                        clientId("disk-error"),
                        "type",
                        "IMAGE",
                        "text",
                        "500k",
                        "image",
                        Map.of(
                                "mediaType",
                                "image/png",
                                "dataBase64",
                                Base64.getEncoder().encodeToString(bytes.toByteArray())));
        int before = calls.get();
        JsonNode failed = send(chat, payload);
        assertThat(draft(failed)).isEqualTo(initial);
        assertThat(failed.path("messages").get(0).path("attachment").has("url")).isFalse();
        assertThat(calls.get()).isEqualTo(before + 1);
        assertThat(imageDirectory.resolve(chat)).hasContent("directory-blocked");
        Files.delete(imageDirectory.resolve(chat));
        assertThat(send(chat, payload)).isEqualTo(failed);
        assertThat(calls.get()).isEqualTo(before + 1);
        assertThat(imageDirectory.resolve(chat)).doesNotExist();
    }

    @Test
    void retiredSelectionActionsAndInvalidWireTypesCreateNoTurn() throws Exception {
        String chat = open();
        for (String body :
                List.of(
                        "{\"clientMessageId\":\"bad\",\"type\":\"TEXT\",\"text\":500}",
                        "{\"clientMessageId\":\"bad\",\"type\":\"TEXT\",\"text\":\"hello\",\"unknown\":true}",
                        "{\"clientMessageId\":\"bad\",\"type\":\"ACTION\",\"action\":{\"draftId\":\"d\",\"version\":1,\"option_ref\":\"r\"}}",
                        "{\"clientMessageId\":\"bad\",\"type\":\"ACTION\",\"action\":{\"draftId\":\"d\",\"version\":1,\"changes\":{\"amount\":\"500\"}}}")) {
            mvc.perform(
                            post("/sami/v1/chats/" + chat + "/messages")
                                    .header("X-Test-CustomerId", "demo-alice")
                                    .contentType("application/json")
                                    .content(body))
                    .andExpect(status().isBadRequest());
        }
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_turn WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isZero();
    }

    @Test
    void languageHeaderWinsOverLegacyBodyAndNeverLeaksMetadataToAi() throws Exception {
        String chat = open();
        String first =
                mvc.perform(
                                post("/sami/v1/chats/" + chat + "/messages")
                                        .header("X-Test-CustomerId", "demo-alice")
                                        .header("X-LanguageCode", "en-US")
                                        .header("X-DeviceId", "private-device")
                                        .header("X-TraceId", "private-trace")
                                        .header("Signature", "private-signature")
                                        .contentType("application/json")
                                        .content(
                                                """
                    {"clientMessageId":"65edf0d2-00a0-4606-87f9-b2bbe8b8edcf","type":"TEXT","text":"500k","language":"vi"}
                    """))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        assertThat(sent.get().path("language").asString()).isEqualTo("en");
        assertThat(sent.get().toString())
                .doesNotContain("private-device", "private-trace", "private-signature");
        String retry =
                mvc.perform(
                                post("/sami/v1/chats/" + chat + "/messages")
                                        .header("X-Test-CustomerId", "demo-alice")
                                        .header("X-LanguageCode", "vi")
                                        .header("X-TraceId", "retry-trace")
                                        .header("X-Nonce", "retry-nonce")
                                        .contentType("application/json")
                                        .content(
                                                """
                    {"clientMessageId":"65edf0d2-00a0-4606-87f9-b2bbe8b8edcf","type":"TEXT","text":"500k","language":"vi"}
                    """))
                        .andExpect(status().isOk())
                        .andExpect(header().string("X-TraceId", "retry-trace"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        assertThat(json.readTree(retry)).isEqualTo(json.readTree(first));
    }

    @Test
    void unsupportedLanguageHeaderReturnsAChatError() throws Exception {
        mvc.perform(
                        post("/sami/v1/chats")
                                .header("X-Test-CustomerId", "demo-alice")
                                .header("X-LanguageCode", "xx"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("013.S01.400.07"));
    }
}
