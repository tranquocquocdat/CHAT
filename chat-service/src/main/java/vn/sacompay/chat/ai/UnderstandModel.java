package vn.sacompay.chat.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.springframework.ai.model.*;

import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.transfer.AmountParser;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

/** Spring AI adapter for the business API or local Ollama; no provider chat memory. */
public final class UnderstandModel
        implements Model<UnderstandModel.Request, UnderstandModel.Response> {
    public record Message(String text, Map<String, Object> image) {}

    public record History(String summary, List<Map<String, Object>> turns) {}

    public record Payload(
            int schema_version,
            String request_id,
            String turn_id,
            String language,
            List<String> intents_enabled,
            Message message,
            Map<String, Object> task_state,
            History history) {}

    public record Request(Payload input) implements ModelRequest<Payload> {
        public Payload getInstructions() {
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
            map.put("prompt_version", promptVersion);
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
        this(json, baseUrl, key, timeoutMs, "contract", "qwen2.5:3b");
    }

    public UnderstandModel(
            Json json, String baseUrl, String key, long timeoutMs, String provider, String model) {
        this.json = json;
        this.key = key;
        this.provider = provider == null ? "contract" : provider.trim().toLowerCase(Locale.ROOT);
        if (!Set.of("contract", "azure", "ollama").contains(this.provider))
            throw new IllegalArgumentException("Unsupported AI provider: " + provider);
        this.model = model == null || model.isBlank() ? "qwen2.5:3b" : model.trim();
        this.timeout = Duration.ofMillis(timeoutMs);
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        this.uri =
                URI.create(
                        this.provider.equals("ollama")
                                ? baseUrl.trim().replaceFirst("/+$", "") + "/api/chat"
                                : baseUrl.trim().replaceFirst("/+$", "")
                                        + "/internal/ai/v1/understand");
    }

    @Override
    public Response call(Request input) {
        Payload payload = input.input;
        try {
            HttpRequest.Builder builder =
                    HttpRequest.newBuilder(uri)
                            .timeout(timeout)
                            .header("Content-Type", "application/json");
            if (!provider.equals("ollama")) {
                builder.header("X-Internal-Key", key).header("X-Request-Id", payload.request_id);
            }
            String requestBody =
                    provider.equals("ollama") ? ollamaRequest(payload) : json.write(payload);
            var request = builder.POST(HttpRequest.BodyPublishers.ofString(requestBody)).build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200)
                throw new Failure(
                        switch (response.statusCode()) {
                            case 400 -> "AI_BAD_REQUEST";
                            case 401 -> "AI_UNAUTHORIZED";
                            case 413 -> "AI_IMAGE_TOO_LARGE";
                            case 422 -> "AI_OUTPUT_INVALID";
                            case 429 -> "AI_RATE_LIMITED";
                            case 504 -> "AI_TIMEOUT";
                            default -> "AI_UNAVAILABLE";
                        });
            JsonNode node;
            try {
                node =
                        provider.equals("ollama")
                                ? ollamaOutput(response.body(), payload)
                                : json.node(response.body());
                validate(node, payload);
            } catch (RuntimeException e) {
                throw new Failure("AI_OUTPUT_INVALID");
            }
            var cleaned = node.deepCopy();
            if (cleaned.path("fields").isObject())
                ((com.fasterxml.jackson.databind.node.ObjectNode) cleaned.path("fields"))
                        .retain(supportedFields(node.path("intent").asText()));
            UnderstandResponse output;
            try {
                output = json.mapper.treeToValue(cleaned, UnderstandResponse.class);
            } catch (Exception e) {
                throw new Failure("AI_OUTPUT_INVALID");
            }
            return new Response(new Result(output));
        } catch (Failure e) {
            throw e;
        } catch (HttpTimeoutException e) {
            throw new Failure("AI_TIMEOUT");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Failure("AI_UNAVAILABLE");
        } catch (Exception e) {
            throw new Failure("AI_UNAVAILABLE");
        }
    }

    private static void require(boolean condition) {
        if (!condition) throw new IllegalArgumentException("Invalid AI envelope");
    }

    private String ollamaRequest(Payload payload) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("stream", false);
        try (var schema =
                UnderstandModel.class.getResourceAsStream("/ai/ollama-understand.schema.json")) {
            if (schema == null) throw new IllegalStateException("Missing Ollama response schema");
            body.put("format", json.mapper.readTree(schema));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read Ollama response schema", e);
        }
        body.put("options", Map.of("temperature", 0));
        ObjectNode content = json.mapper.valueToTree(payload);
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("role", "user");
        if (payload.message != null && payload.message.image != null) {
            Object encoded = payload.message.image.get("data_base64");
            if (encoded instanceof String data && !data.isBlank())
                user.put("images", List.of(data));
            ((ObjectNode) content.path("message").path("image")).remove("data_base64");
        }
        user.put("content", json.write(content));
        body.put(
                "messages",
                List.of(
                        Map.of(
                                "role",
                                "system",
                                "content",
                                "You are a Vietnamese transfer and mobile-topup understanding extractor. "
                                        + "Return only valid JSON. "
                                        + "The exact response shape is: "
                                        + "{\"schema_version\":1,\"request_id\":\"same-request-id\","
                                        + "\"intent\":\"transfer.domestic\",\"relation\":\"continue\","
                                        + "\"change_type\":\"fill\",\"language\":\"vi\","
                                        + "\"fields\":{\"amount\":[{\"value\":500000,\"evidence\":\"500k\",\"from\":\"text\"}]},"
                                        + "\"secondary\":[],"
                                        + "\"safety\":{\"prompt_attack\":false,\"location\":\"text\"},"
                                        + "\"meta\":{\"prompt_version\":\"ollama.local\"},\"image\":null}. "
                                        + "Use evidence exactly copied from the current text or image. "
                                        + "For text amount 500k, value must be integer 500000. "
                                        + "For text amount 1tr2, value must be integer 1200000. "
                                        + "Never infer bank, account number, recipient name, or amount. "
                                        + "Never put a string inside fields.amount; it must be an array of candidate objects. "
                                        + "Allowed intent: transfer.domestic, mobile.topup or unknown. "
                                        + "For Chuyển mẹ 500k use intent transfer.domestic, even without bank or account details. "
                                        + "Chat resolves recipient aliases; absent recipient details do not make a transfer request unknown. "
                                        + "mobile.topup extracts phone_number and amount, never account_no. "
                                        + "For Nạp 50k cho số 0981234567 use intent mobile.topup and fields "
                                        + "{\"phone_number\":[{\"value\":\"0981234567\",\"evidence\":\"0981234567\",\"from\":\"text\"}],"
                                        + "\"amount\":[{\"value\":50000,\"evidence\":\"50k\",\"from\":\"text\"}]}. "
                                        + "A request explicitly switching task_type uses relation new. "
                                        + "Use task_state and last_question to distinguish a new request from continuing the current task. "
                                        + "Use unknown when the current message expresses neither supported intent. "
                                        + "Allowed relation: new, continue, other. "
                                        + "Allowed change_type: fill, correction, new_recipient, cancel, none."),
                        user));
        return json.write(body);
    }

    private JsonNode ollamaOutput(String responseBody, Payload payload) {
        JsonNode envelope = json.node(responseBody);
        JsonNode content = envelope.path("message").path("content");
        if (!content.isTextual()) throw new IllegalArgumentException("Missing Ollama content");
        String text = content.textValue().trim();
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start)
            throw new IllegalArgumentException("Ollama returned no JSON object");
        JsonNode node = json.node(text.substring(start, end + 1));
        if (node.isObject()) {
            ObjectNode root = (ObjectNode) node;
            root.put("schema_version", 1).put("request_id", payload.request_id);
            root.put("language", payload.language);
            normalizeOllamaFields(root, payload);
            if (!root.has("safety")) root.putObject("safety").put("prompt_attack", false);
            if (!root.has("secondary")) root.putArray("secondary");
            if (!root.has("needs")) root.putArray("needs");
            if (!root.has("meta")) root.putObject("meta").put("prompt_version", "ollama." + model);
        }
        return node;
    }

    private void normalizeOllamaFields(ObjectNode root, Payload payload) {
        if (!root.has("fields")) root.putObject("fields");
        if (!root.path("fields").isObject()) return;
        ObjectNode fields = (ObjectNode) root.path("fields");
        JsonNode amount = fields.get("amount");
        // A candidate already carries its own evidence and origin. Preserve all candidates,
        // including invalid ones, for the usual validation and verification to decide.
        if (amount == null || amount.isArray()) return;
        if (amount.isNull()) {
            fields.remove("amount");
            return;
        }
        if (!amount.isTextual() && !amount.isIntegralNumber()) return;
        var parsed = AmountParser.parse(amount.asText());
        if (parsed.isEmpty()) {
            fields.remove("amount");
            return;
        }
        String evidence =
                payload.message != null ? Objects.toString(payload.message.text(), "").trim() : "";
        JsonNode evidenceNode = root.get("evidence");
        if (evidenceNode != null) {
            if (evidenceNode.isObject() && evidenceNode.get("amount") != null)
                evidence = evidenceNode.get("amount").asText(evidence);
            else if (evidenceNode.isArray() && !evidenceNode.isEmpty())
                evidence = evidenceNode.get(0).asText(evidence);
            else if (evidenceNode.isTextual()) evidence = evidenceNode.textValue();
        }
        if (evidence.isBlank()) evidence = amount.asText();
        fields.putArray("amount")
                .addObject()
                .put("value", parsed.getAsLong())
                .put("evidence", evidence)
                .put("from", "text");
        root.remove("evidence");
    }

    private static boolean member(JsonNode n, String... choices) {
        return n.isTextual() && Set.of(choices).contains(n.textValue());
    }

    private static void validate(JsonNode n, Payload p) {
        require(
                n != null
                        && n.isObject()
                        && n.path("schema_version").isIntegralNumber()
                        && n.path("schema_version").intValue() == 1);
        require(
                n.path("request_id").isTextual()
                        && p.request_id.equals(n.path("request_id").textValue()));
        require(
                n.path("intent").isTextual()
                        && p.intents_enabled.contains(n.path("intent").textValue()));
        require(
                member(n.path("relation"), "new", "continue", "other")
                        && member(
                                n.path("change_type"),
                                "fill",
                                "correction",
                                "new_recipient",
                                "cancel",
                                "none"));
        require(
                member(n.path("language"), "vi", "en")
                        && n.path("meta").isObject()
                        && n.path("meta").path("prompt_version").isTextual()
                        && !n.path("meta").path("prompt_version").textValue().isBlank());
        JsonNode fields = n.path("fields");
        require(fields.isMissingNode() || fields.isObject());
        for (String field : supportedFields(n.path("intent").asText())) {
            JsonNode candidates = fields.path(field);
            if (candidates.isMissingNode()) continue;
            require(candidates.isArray());
            for (JsonNode c : candidates) {
                require(
                        c.isObject()
                                && c.path("evidence").isTextual()
                                && !c.path("evidence").textValue().isBlank()
                                && member(c.path("from"), "text", "image"));
                require(
                        field.equals("amount")
                                ? c.path("value").isIntegralNumber()
                                        && c.path("value").canConvertToLong()
                                        && c.path("value").longValue() > 0
                                : c.path("value").isTextual());
            }
        }
        JsonNode safety = n.path("safety");
        if (!safety.isMissingNode()) {
            require(safety.isObject() && safety.path("prompt_attack").isBoolean());
            require(
                    !safety.hasNonNull("location")
                            || member(safety.path("location"), "text", "image"));
        }
        JsonNode objection = n.path("objection");
        if (!objection.isMissingNode() && !objection.isNull())
            require(
                    objection.isObject()
                            && objection.path("field").isTextual()
                            && objection.path("claim").isTextual()
                            && objection.path("evidence").isTextual());
        JsonNode image = n.path("image");
        if (!image.isMissingNode() && !image.isNull()) {
            require(
                    p.message.image != null
                            && image.isObject()
                            && member(
                                    image.path("status"),
                                    "OK",
                                    "TIMEOUT",
                                    "ERROR",
                                    "NOT_A_DOCUMENT"));
            require(!image.hasNonNull("description") || image.path("description").isTextual());
        }
        if (n.has("secondary")) {
            require(n.path("secondary").isArray());
            for (JsonNode s : n.path("secondary"))
                require(
                        s.isObject()
                                && s.path("intent").isTextual()
                                && s.path("query").isTextual());
        }
    }

    private static List<String> supportedFields(String intent) {
        return switch (intent) {
            case "mobile.topup" -> List.of("phone_number", "amount");
            case "transfer.domestic" ->
                    List.of("bank", "account_no", "amount", "reference", "recipient_name_on_image");
            default -> List.of();
        };
    }
}
