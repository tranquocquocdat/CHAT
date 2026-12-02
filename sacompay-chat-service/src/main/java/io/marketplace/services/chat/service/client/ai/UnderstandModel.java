package io.marketplace.services.chat.service.client.ai;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.common.constant.AiJsonField;
import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.constant.ErrorCode;
import io.marketplace.services.chat.common.constant.IntegrationContract;
import io.marketplace.services.chat.model.ai.UnderstandRequest;
import io.marketplace.services.chat.model.ai.UnderstandResponse;
import io.marketplace.services.chat.utils.AmountParser;
import io.marketplace.services.chat.utils.Json;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import org.springframework.ai.model.*;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** Spring AI adapter for the business API or local Ollama; no provider chat memory. */
public final class UnderstandModel
        implements Model<UnderstandModel.Request, UnderstandModel.Response> {
    public record Request(UnderstandRequest input) implements ModelRequest<UnderstandRequest> {
        public UnderstandRequest getInstructions() {
            return input;
        }

        public ModelOptions getOptions() {
            return null;
        }
    }

    public record Result(UnderstandResponse output) implements ModelResult<UnderstandResponse> {
        public UnderstandResponse getOutput() {
            return output;
        }

        public ResultMetadata getMetadata() {
            return new ResultMetadata() {};
        }
    }

    public static final class Metadata extends AbstractResponseMetadata
            implements ResponseMetadata {
        Metadata(String promptVersion) {
            map.put(AiJsonField.PROMPT_VERSION, promptVersion);
        }
    }

    public record Response(Result result) implements ModelResponse<Result> {
        public Result getResult() {
            return result;
        }

        public List<Result> getResults() {
            return List.of(result);
        }

        public ResponseMetadata getMetadata() {
            return new Metadata(result.output.meta().prompt_version());
        }
    }

    public static final class Failure extends RuntimeException {
        final String code;

        Failure(String code) {
            super(code);
            this.code = code;
        }
    }

    private final HttpClient http;
    private final URI uri;
    private final String key;
    private final String provider;
    private final String model;
    private final Duration timeout;
    private final Json json;

    public UnderstandModel(Json json, String baseUrl, String key, long timeoutMs) {
        this(
                json,
                baseUrl,
                key,
                timeoutMs,
                AiContract.PROVIDER_CONTRACT,
                AiContract.DEFAULT_OLLAMA_MODEL);
    }

    public UnderstandModel(
            Json json, String baseUrl, String key, long timeoutMs, String provider, String model) {
        this.json = json;
        this.key = key;
        this.provider =
                provider == null
                        ? AiContract.PROVIDER_CONTRACT
                        : provider.trim().toLowerCase(Locale.ROOT);
        if (!Set.of(
                        AiContract.PROVIDER_CONTRACT,
                        AiContract.PROVIDER_AZURE,
                        AiContract.PROVIDER_OLLAMA)
                .contains(this.provider))
            throw new IllegalArgumentException("Unsupported AI provider: " + provider);
        this.model =
                model == null || model.isBlank() ? AiContract.DEFAULT_OLLAMA_MODEL : model.trim();
        this.timeout = Duration.ofMillis(timeoutMs);
        this.http =
                HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(AiContract.CONNECT_TIMEOUT_SECONDS))
                        .build();
        this.uri =
                URI.create(
                        this.provider.equals(AiContract.PROVIDER_OLLAMA)
                                ? baseUrl.trim().replaceFirst("/+$", "")
                                        + AiContract.OLLAMA_CHAT_PATH
                                : baseUrl.trim().replaceFirst("/+$", "")
                                        + AiContract.UNDERSTAND_PATH);
    }

    @Override
    public Response call(Request input) {
        UnderstandRequest payload = input.input;
        try {
            HttpRequest.Builder builder =
                    HttpRequest.newBuilder(uri)
                            .timeout(timeout)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
            if (!provider.equals(AiContract.PROVIDER_OLLAMA)) {
                builder.header(IntegrationContract.INTERNAL_KEY_HEADER, key)
                        .header(IntegrationContract.REQUEST_ID_HEADER, payload.requestId());
            }
            String requestBody =
                    provider.equals(AiContract.PROVIDER_OLLAMA)
                            ? ollamaRequest(payload)
                            : json.write(payload);
            var request = builder.POST(HttpRequest.BodyPublishers.ofString(requestBody)).build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != ErrorCode.OK)
                throw new Failure(
                        switch (response.statusCode()) {
                            case ErrorCode.BAD_REQUEST -> ErrorCode.AI_BAD_REQUEST;
                            case ErrorCode.UNAUTHORIZED -> ErrorCode.AI_UNAUTHORIZED;
                            case ErrorCode.PAYLOAD_TOO_LARGE -> ErrorCode.AI_IMAGE_TOO_LARGE;
                            case ErrorCode.UNPROCESSABLE_ENTITY -> ErrorCode.AI_OUTPUT_INVALID;
                            case ErrorCode.TOO_MANY_REQUESTS -> ErrorCode.AI_RATE_LIMITED;
                            case ErrorCode.GATEWAY_TIMEOUT -> ErrorCode.AI_TIMEOUT;
                            default -> ErrorCode.AI_UNAVAILABLE;
                        });
            JsonNode node;
            try {
                node =
                        provider.equals(AiContract.PROVIDER_OLLAMA)
                                ? ollamaOutput(response.body(), payload)
                                : json.node(response.body());
                checkRequestId(node, payload);
            } catch (RuntimeException e) {
                throw new Failure(ErrorCode.AI_OUTPUT_INVALID);
            }
            var cleaned = node.deepCopy();
            if (cleaned.path(AiJsonField.FIELDS).isObject())
                ((ObjectNode) cleaned.path(AiJsonField.FIELDS))
                        .retain(supportedFields(node.path(AiJsonField.INTENT).asText()));
            UnderstandResponse output;
            try {
                output = json.mapper.treeToValue(cleaned, UnderstandResponse.class);
            } catch (Exception e) {
                throw new Failure(ErrorCode.AI_OUTPUT_INVALID);
            }
            return new Response(new Result(output));
        } catch (Failure e) {
            throw e;
        } catch (HttpTimeoutException e) {
            throw new Failure(ErrorCode.AI_TIMEOUT);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Failure(ErrorCode.AI_UNAVAILABLE);
        } catch (Exception e) {
            throw new Failure(ErrorCode.AI_UNAVAILABLE);
        }
    }

    private static void require(boolean condition) {
        if (!condition) throw new IllegalArgumentException("Invalid AI envelope");
    }

    private static String ollamaPrompt() {
        try (var stream =
                UnderstandModel.class.getResourceAsStream(AiContract.OLLAMA_PROMPT_RESOURCE)) {
            if (stream == null) throw new IllegalStateException("Missing Ollama prompt");
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read Ollama prompt", e);
        }
    }

    private String ollamaRequest(UnderstandRequest payload) {
        JsonNode format;
        try (var schema =
                UnderstandModel.class.getResourceAsStream(AiContract.OLLAMA_SCHEMA_RESOURCE)) {
            if (schema == null) throw new IllegalStateException("Missing Ollama response schema");
            format = json.mapper.readTree(schema);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read Ollama response schema", e);
        }
        UnderstandRequest content = payload;
        List<String> images = null;
        if (payload.message() != null && payload.message().image() != null) {
            var image = payload.message().image();
            if (image.dataBase64() != null && !image.dataBase64().isBlank())
                images = List.of(image.dataBase64());
            content =
                    new UnderstandRequest(
                            payload.schemaVersion(),
                            payload.requestId(),
                            payload.turnId(),
                            payload.language(),
                            payload.intentsEnabled(),
                            new UnderstandRequest.Message(
                                    payload.message().text(), image.withoutData()),
                            payload.taskState(),
                            payload.history());
        }
        var user = new OllamaMessage(AiContract.ROLE_USER, json.write(content), images);
        var system = new OllamaMessage(AiContract.ROLE_SYSTEM, ollamaPrompt(), null);
        return json.write(
                new OllamaRequest(
                        model,
                        false,
                        format,
                        new OllamaOptions(AiContract.OLLAMA_TEMPERATURE),
                        List.of(system, user)));
    }

    private record OllamaRequest(
            String model,
            boolean stream,
            JsonNode format,
            OllamaOptions options,
            List<OllamaMessage> messages) {}

    private record OllamaOptions(int temperature) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record OllamaMessage(String role, String content, List<String> images) {}

    private JsonNode ollamaOutput(String responseBody, UnderstandRequest payload) {
        JsonNode envelope = json.node(responseBody);
        JsonNode content = envelope.path(AiJsonField.MESSAGE).path(AiJsonField.CONTENT);
        if (!content.isTextual()) throw new IllegalArgumentException("Missing Ollama content");
        String text = content.textValue().trim();
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start)
            throw new IllegalArgumentException("Ollama returned no JSON object");
        JsonNode node = json.node(text.substring(start, end + 1));
        if (node.isObject()) {
            ObjectNode root = (ObjectNode) node;
            root.put(AiJsonField.SCHEMA_VERSION, AiContract.SCHEMA_VERSION)
                    .put(AiJsonField.REQUEST_ID, payload.requestId());
            root.put(AiJsonField.LANGUAGE, payload.language());
            normalizeOllamaFields(root, payload);
            if (!root.has(AiJsonField.SAFETY))
                root.putObject(AiJsonField.SAFETY).put(AiJsonField.PROMPT_ATTACK, false);
            if (!root.has(AiJsonField.META))
                root.putObject(AiJsonField.META)
                        .put(
                                AiJsonField.PROMPT_VERSION,
                                AiContract.OLLAMA_PROMPT_VERSION_PREFIX + model);
        }
        return node;
    }

    private void normalizeOllamaFields(ObjectNode root, UnderstandRequest payload) {
        if (!root.has(AiJsonField.FIELDS)) root.putObject(AiJsonField.FIELDS);
        if (!root.path(AiJsonField.FIELDS).isObject()) return;
        ObjectNode fields = (ObjectNode) root.path(AiJsonField.FIELDS);
        JsonNode amount = fields.get(DraftField.AMOUNT);
        // A candidate already carries its own evidence and origin. Preserve all candidates,
        // including invalid ones, for the usual validation and verification to decide.
        if (amount == null || amount.isArray()) return;
        if (amount.isNull()) {
            fields.remove(DraftField.AMOUNT);
            return;
        }
        if (!amount.isTextual() && !amount.isIntegralNumber()) return;
        var parsed = AmountParser.parse(amount.asText());
        if (parsed.isEmpty()) {
            fields.remove(DraftField.AMOUNT);
            return;
        }
        String evidence =
                payload.message() != null
                        ? Objects.toString(payload.message().text(), "").trim()
                        : "";
        JsonNode evidenceNode = root.get(AiJsonField.EVIDENCE);
        if (evidenceNode != null) {
            if (evidenceNode.isObject() && evidenceNode.get(DraftField.AMOUNT) != null)
                evidence = evidenceNode.get(DraftField.AMOUNT).asText(evidence);
            else if (evidenceNode.isArray() && !evidenceNode.isEmpty())
                evidence = evidenceNode.get(0).asText(evidence);
            else if (evidenceNode.isTextual()) evidence = evidenceNode.textValue();
        }
        if (evidence.isBlank()) evidence = amount.asText();
        fields.putArray(DraftField.AMOUNT)
                .addObject()
                .put(AiJsonField.VALUE, parsed.getAsLong())
                .put(AiJsonField.EVIDENCE, evidence)
                .put(AiJsonField.FROM, AiContract.SOURCE_TEXT);
        root.remove(AiJsonField.EVIDENCE);
    }

    private static boolean member(JsonNode n, String... choices) {
        return n.isTextual() && Set.of(choices).contains(n.textValue());
    }

    private static void checkRequestId(JsonNode node, UnderstandRequest request) {
        // Keep response correlation; upstream owns its extraction schema and metadata.
        require(request.requestId().equals(node.path(AiJsonField.REQUEST_ID).asText()));
    }

    private static List<String> supportedFields(String intent) {
        return switch (intent) {
            case AiContract.INTENT_TOPUP -> List.of(DraftField.PHONE_NUMBER, DraftField.AMOUNT);
            case AiContract.INTENT_TRANSFER ->
                    List.of(
                            DraftField.BANK,
                            DraftField.ACCOUNT_NO,
                            DraftField.AMOUNT,
                            DraftField.REFERENCE);
            default -> List.of();
        };
    }
}
