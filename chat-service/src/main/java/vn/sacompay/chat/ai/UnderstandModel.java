package vn.sacompay.chat.ai;

import vn.sacompay.chat.support.Json;

import vn.sacompay.chat.ai.dto.UnderstandResponse;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.ai.model.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

/** Spring AI adapter for the documented business API; no provider chat protocol or chat memory. */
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
        this(json, baseUrl, key, timeoutMs, "contract", "qwen2.5:1.5b");
    }

    public UnderstandModel(
            Json json,
            String baseUrl,
            String key,
            long timeoutMs,
            String provider,
            String model) {
        this.json = json;
        this.key = key;
        this.provider = provider == null ? "contract" : provider.trim().toLowerCase();
        this.model = model == null || model.isBlank() ? "qwen2.5:1.5b" : model.trim();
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
                builder.header("X-Internal-Key", key)
                        .header("X-Request-Id", payload.request_id);
            }
            String requestBody =
                    provider.equals("ollama")
                            ? ollamaRequest(payload)
                            : json.write(payload);
            var request =
                    builder
                            .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                            .build();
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
        body.put("format", "json");
        body.put(
                "messages",
                List.of(
                        Map.of(
                                "role",
                                "system",
                                "content",
                                "You are a Vietnamese transfer-understanding extractor. "
                                        + "Return only valid JSON matching the supplied response contract. "
                                        + "Use evidence exactly copied from the current text or image. "
                                        + "Never infer bank, account number, recipient name, or amount. "
                                        + "For an amount, evidence must contain the source amount token and value must be positive VND integer. "
                                        + "Allowed intent: transfer.domestic, mobile.topup or unknown. "
                                        + "Allowed relation: new, continue, other. "
                                        + "Allowed change_type: fill, correction, new_recipient, cancel, none."),
                        Map.of(
                                "role",
                                "user",
                                "content",
                                json.write(payload))));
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
            ((com.fasterxml.jackson.databind.node.ObjectNode) node)
                    .put("schema_version", 1)
                    .put("request_id", payload.request_id)
                    .put("language", payload.language);
            if (!node.has("meta"))
                ((com.fasterxml.jackson.databind.node.ObjectNode) node)
                        .putObject("meta")
                        .put("prompt_version", "ollama." + model);
        }
        return node;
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
