package vn.sacompay.chat.api;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;
import tools.jackson.core.JacksonException;
import vn.sacompay.chat.api.dto.InboundMessage;
import vn.sacompay.chat.generated.model.MessageRequest;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.validation.MessageValidator;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;

/** Preserve original JSON presence/types and hash before the generated model binds it. */
@ControllerAdvice
public class StrictMessageBodyAdvice extends RequestBodyAdviceAdapter {
    private static final String INBOUND = StrictMessageBodyAdvice.class.getName() + ".inbound";
    private final Json json;
    private final HttpServletRequest request;
    private final MessageValidator validator;

    public StrictMessageBodyAdvice(
            Json json, HttpServletRequest request, MessageValidator validator) {
        this.json = json;
        this.request = request;
        this.validator = validator;
    }

    @Override
    public boolean supports(
            MethodParameter parameter,
            Type targetType,
            Class<? extends HttpMessageConverter<?>> converterType) {
        return parameter.getParameterType() == MessageRequest.class;
    }

    @Override
    public HttpInputMessage beforeBodyRead(
            HttpInputMessage input,
            MethodParameter parameter,
            Type targetType,
            Class<? extends HttpMessageConverter<?>> converterType)
            throws IOException {
        byte[] body = input.getBody().readAllBytes();
        try {
            var decoded = json.mapper.readValue(body, InboundMessage.class);
            var value = decoded.message();
            var message =
                    new vn.sacompay.chat.api.dto.MessageRequest(
                            value.clientMessageId(),
                            value.type(),
                            value.text(),
                            RequestContext.from(request).languageCode(),
                            value.image(),
                            value.action());
            // Hash only the original JSON body. Transport metadata can change on retry.
            var inbound = new InboundMessage(message, decoded.payloadHash());
            validator.validateFields(message);
            request.setAttribute(INBOUND, inbound);
        } catch (JacksonException e) {
            throw new HttpMessageNotReadableException("Invalid chat request", e, input);
        }
        return new HttpInputMessage() {
            public HttpHeaders getHeaders() {
                return input.getHeaders();
            }

            public InputStream getBody() {
                return new ByteArrayInputStream(body);
            }
        };
    }

    public static InboundMessage inbound(HttpServletRequest request) {
        if (request.getAttribute(INBOUND) instanceof InboundMessage inbound) return inbound;
        throw new IllegalStateException("Strict chat request was not decoded");
    }
}
