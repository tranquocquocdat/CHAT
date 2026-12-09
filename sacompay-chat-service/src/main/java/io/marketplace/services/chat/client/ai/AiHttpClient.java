package io.marketplace.services.chat.client.ai;

import io.marketplace.services.chat.client.ai.request.UnderstandRequest;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.common.constant.IntegrationContract;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.utils.Json;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

import lombok.extern.slf4j.Slf4j;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.AbstractJacksonHttpMessageConverter;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.time.Duration;

@Slf4j
public final class AiHttpClient {
    private static final Validator PAYLOAD_VALIDATOR =
            Validation.buildDefaultValidatorFactory().getValidator();

    public static final class Failure extends RuntimeException {
        final String code;

        Failure(String code) {
            super(code);
            this.code = code;
        }
    }

    private final RestClient restClient;
    private final URI uri;

    public AiHttpClient(Json json, String baseUrl, String key, long timeoutMs) {
        this.uri = URI.create(baseUrl.trim().replaceFirst("/+$", "") + AiContract.UNDERSTAND_PATH);
        SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(Duration.ofSeconds(AiContract.CONNECT_TIMEOUT_SECONDS));
        requests.setReadTimeout(Duration.ofMillis(timeoutMs));
        this.restClient =
                RestClient.builder()
                        .requestFactory(requests)
                        .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .defaultHeader(IntegrationContract.INTERNAL_KEY_HEADER, key)
                        .configureMessageConverters(
                                converters ->
                                        converters
                                                .disableDefaults()
                                                .withJsonConverter(jsonConverter(json)))
                        .build();
    }

    public UnderstandResponse understand(UnderstandRequest payload) {
        try {
            if (!PAYLOAD_VALIDATOR.validate(payload).isEmpty()) {
                throw new Failure(ErrorCode.AI_BAD_REQUEST);
            }
            UnderstandResponse output =
                    restClient
                            .post()
                            .uri(uri)
                            .header(IntegrationContract.REQUEST_ID_HEADER, payload.requestId())
                            .body(payload)
                            .exchange(
                                    (request, response) -> {
                                        int status = response.getStatusCode().value();
                                        if (status != ErrorCode.OK) {
                                            throw new Failure(
                                                    switch (status) {
                                                        case ErrorCode.BAD_REQUEST ->
                                                                ErrorCode.AI_BAD_REQUEST;
                                                        case ErrorCode.UNAUTHORIZED ->
                                                                ErrorCode.AI_UNAUTHORIZED;
                                                        case ErrorCode.PAYLOAD_TOO_LARGE ->
                                                                ErrorCode.AI_IMAGE_TOO_LARGE;
                                                        case ErrorCode.UNPROCESSABLE_ENTITY ->
                                                                ErrorCode.AI_OUTPUT_INVALID;
                                                        case ErrorCode.TOO_MANY_REQUESTS ->
                                                                ErrorCode.AI_RATE_LIMITED;
                                                        case ErrorCode.GATEWAY_TIMEOUT ->
                                                                ErrorCode.AI_TIMEOUT;
                                                        default -> ErrorCode.AI_UNAVAILABLE;
                                                    });
                                        }
                                        return response.bodyTo(UnderstandResponse.class);
                                    });
            log.debug(
                    "AI understand response: requestId={}, response={}",
                    payload.requestId(),
                    output);
            if (output == null || !payload.requestId().equals(output.request_id())) {
                throw new Failure(ErrorCode.AI_OUTPUT_INVALID);
            }
            return output;
        } catch (Failure e) {
            throw e;
        } catch (RestClientException e) {
            if (e.contains(SocketTimeoutException.class)) {
                throw new Failure(ErrorCode.AI_TIMEOUT);
            }
            if (e.contains(IOException.class)) {
                throw new Failure(ErrorCode.AI_UNAVAILABLE);
            }
            throw new Failure(ErrorCode.AI_OUTPUT_INVALID);
        } catch (Exception e) {
            throw new Failure(ErrorCode.AI_UNAVAILABLE);
        }
    }

    private static AbstractJacksonHttpMessageConverter<ObjectMapper> jsonConverter(Json json) {
        return new AbstractJacksonHttpMessageConverter<>(
                json.mapper, MediaType.APPLICATION_JSON, MediaType.ALL) {};
    }
}
