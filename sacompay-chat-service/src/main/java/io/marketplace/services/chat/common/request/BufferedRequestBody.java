package io.marketplace.services.chat.common.request;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

/** Replay the original bytes for generated binding after strict inspection. */
public record BufferedRequestBody(byte[] bytes, HttpHeaders headers) implements HttpInputMessage {
    public InputStream getBody() {
        return new ByteArrayInputStream(bytes);
    }

    public HttpHeaders getHeaders() {
        return headers;
    }
}
