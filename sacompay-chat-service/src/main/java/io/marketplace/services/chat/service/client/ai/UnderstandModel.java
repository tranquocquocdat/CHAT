package io.marketplace.services.chat.service.client.ai;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.common.constant.AiJsonField;
import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.constant.ErrorCode;
import io.marketplace.services.chat.common.constant.IntegrationContract;
import io.marketplace.services.chat.model.ai.request.UnderstandRequest;
import io.marketplace.services.chat.model.ai.response.UnderstandResponse;
import io.marketplace.services.chat.utils.Json;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.springframework.ai.model.*;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

/** Spring AI adapter for the Azure business API; no chat memory. */
public final class UnderstandModel
        implements Model<UnderstandModel.Request, UnderstandModel.Response> {
    private static final Validator PAYLOAD_VALIDATOR =
            Validation.buildDefaultValidatorFactory().getValidator();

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
            return new Metadata(
                    result.output.meta() == null ? null : result.output.meta().prompt_version());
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
    private final ObjectMapper responseMapper;

    public UnderstandModel(Json json, String baseUrl, String key, long timeoutMs) {
        this.json = json;
        this.responseMapper =
                json.mapper
                        .rebuild()
                        .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                        .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                        .withCoercionConfig(
                                LogicalType.Textual,
                                config ->
                                        config.setCoercion(
                                                        CoercionInputShape.Integer,
                                                        CoercionAction.Fail)
                                                .setCoercion(
                                                        CoercionInputShape.Float,
                                                        CoercionAction.Fail)
                                                .setCoercion(
                                                        CoercionInputShape.Boolean,
                                                        CoercionAction.Fail))
                        .build();
        this.key = key;
        this.timeout = Duration.ofMillis(timeoutMs);
        this.http =
                HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(AiContract.CONNECT_TIMEOUT_SECONDS))
                        .build();
        this.uri = URI.create(baseUrl.trim().replaceFirst("/+$", "") + AiContract.UNDERSTAND_PATH);
    }

    @Override
    public Response call(Request input) {
        UnderstandRequest payload = input.input;
        try {
            if (!PAYLOAD_VALIDATOR.validate(payload).isEmpty())
                throw new Failure(ErrorCode.AI_BAD_REQUEST);
            HttpRequest.Builder builder =
                    HttpRequest.newBuilder(uri)
                            .timeout(timeout)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);

            builder.header(IntegrationContract.INTERNAL_KEY_HEADER, key)
                    .header(IntegrationContract.REQUEST_ID_HEADER, payload.requestId());
            String requestBody = json.write(payload);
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
                node = json.node(response.body());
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
                output = responseMapper.treeToValue(cleaned, UnderstandResponse.class);
                require(PAYLOAD_VALIDATOR.validate(output).isEmpty());
                require(payload.intentsEnabled().contains(output.intent()));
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

    private static void checkRequestId(JsonNode node, UnderstandRequest request) {
        // Keep response correlation; upstream owns its extraction schema and metadata.
        require(request.requestId().equals(node.path(AiJsonField.REQUEST_ID).asText()));
        require(node.path(AiJsonField.SCHEMA_VERSION).isIntegralNumber());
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
