package vn.sacompay.chat.ai.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Common documented non-200 body. The active understand adapter still maps HTTP status codes. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiErrorResponse(Error error) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Error(String code, String message, boolean retryable, String request_id) {}
}
