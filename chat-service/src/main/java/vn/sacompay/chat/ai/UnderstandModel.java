package vn.sacompay.chat.ai;

import vn.sacompay.chat.support.Json;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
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

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Candidate(Object value, String evidence, String from) {
        public String textValue() {
            return Objects.toString(value, "");
        }

        public Long amountValue() {
            if (!(value instanceof Number)) return null;
            try {
                return new java.math.BigDecimal(value.toString()).longValueExact();
            } catch (ArithmeticException | NumberFormatException e) {
                return null;
            }
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Safety(boolean prompt_attack, String location) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Image(String status, String description) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Meta(String prompt_version) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Objection(String field, String claim, String evidence) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Understanding(
            int schema_version,
            String request_id,
            String intent,
            String relation,
            String change_type,
            String language,
            Map<String, List<Candidate>> fields,
            Safety safety,
            Image image,
            Meta meta,
            Objection objection) {
        public Understanding {
            fields = fields == null ? Map.of() : Map.copyOf(fields);
        }

        public List<Candidate> candidates(String field) {
            return fields.getOrDefault(field, List.of());
        }

        public boolean promptAttack() {
            return safety != null && safety.prompt_attack();
        }

        public String imageStatus() {
            return image == null ? "" : Objects.toString(image.status(), "");
        }

        public String imageDescription() {
            return image == null ? "" : Objects.toString(image.description(), "");
        }

        public Understanding withFields(Map<String, List<Candidate>> values) {
            return new Understanding(
                    schema_version,
                    request_id,
                    intent,
                    relation,
                    change_type,
                    language,
                    values,
                    safety,
                    image,
                    meta,
                    objection);
        }

        public Understanding withoutImage() {
            return new Understanding(
                    schema_version,
                    request_id,
                    intent,
                    relation,
                    change_type,
                    language,
                    fields,
                    safety,
                    null,
                    meta,
                    objection);
        }
    }

    public record Result(Understanding output) implements ModelResult<Understanding> {
        public Understanding getOutput() {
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
            return new Metadata(result.output.meta.prompt_version);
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
    private final Duration timeout;
    private final Json json;

    public UnderstandModel(Json json, String baseUrl, String key, long timeoutMs) {
        this.json = json;
        this.uri = URI.create(baseUrl + "/internal/ai/v1/understand");
        this.key = key;
        this.timeout = Duration.ofMillis(timeoutMs);
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    }

    @Override
    public Response call(Request input) {
        Payload payload = input.input;
        try {
            var request =
                    HttpRequest.newBuilder(uri)
                            .timeout(timeout)
                            .header("Content-Type", "application/json")
                            .header("X-Internal-Key", key)
                            .header("X-Request-Id", payload.request_id)
                            .POST(HttpRequest.BodyPublishers.ofString(json.write(payload)))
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
                node = json.node(response.body());
                validate(node, payload);
            } catch (RuntimeException e) {
                throw new Failure("AI_OUTPUT_INVALID");
            }
            var cleaned = node.deepCopy();
            if (cleaned.path("fields").isObject())
                ((com.fasterxml.jackson.databind.node.ObjectNode) cleaned.path("fields"))
                        .retain(
                                "bank",
                                "account_no",
                                "amount",
                                "reference",
                                "recipient_name_on_image");
            Understanding output;
            try {
                output = json.mapper.treeToValue(cleaned, Understanding.class);
            } catch (Exception e) {
                throw new Failure("AI_OUTPUT_INVALID");
            }
            if (output.fields == null)
                output =
                        new Understanding(
                                output.schema_version,
                                output.request_id,
                                output.intent,
                                output.relation,
                                output.change_type,
                                output.language,
                                Map.of(),
                                output.safety,
                                output.image,
                                output.meta,
                                output.objection);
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
        for (String field :
                List.of("bank", "account_no", "amount", "reference", "recipient_name_on_image")) {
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
}
