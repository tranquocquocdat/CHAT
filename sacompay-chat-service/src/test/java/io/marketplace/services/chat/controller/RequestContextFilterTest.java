package io.marketplace.services.chat.controller;

import io.marketplace.services.chat.TestServices;
import io.marketplace.services.chat.common.constant.RequestHeader;
import io.marketplace.services.chat.common.context.RequestContext;
import io.marketplace.services.chat.common.filter.RequestContextFilter;
import io.marketplace.services.chat.utils.Json;
import jakarta.servlet.http.HttpServletRequest;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.assertj.core.api.Assertions.*;
import tools.jackson.databind.ObjectMapper;

class RequestContextFilterTest {
    @Test
    void requiredMetadataRejectsMissingHeadersWithoutCallingBusinessCode() throws Exception {
        var request = new MockHttpServletRequest("POST", "/sami/v1/chats");
        var response = new MockHttpServletResponse();
        var calls = new AtomicInteger();
        new RequestContextFilter(new Json(new ObjectMapper()), true, TestServices.messages())
                .doFilter(request, response, (req, res) -> calls.incrementAndGet());
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentAsString()).contains("INVALID_REQUEST");
        assertThat(calls).hasValue(0);
    }

    @Test
    void acceptsStandardMetadataButDoesNotClaimToVerifySignatureOrIp() throws Exception {
        var request = new MockHttpServletRequest("POST", "/sami/v1/chats");
        for (String header :
                new String[] {
                    RequestHeader.REQUEST_TIME,
                    RequestHeader.DEVICE_ID,
                    RequestHeader.TRACE_ID,
                    RequestHeader.NONCE,
                    RequestHeader.APP_VERSION,
                    RequestHeader.PLATFORM,
                    RequestHeader.SIGNATURE
                }) request.addHeader(header, "test-value");
        request.addHeader(RequestHeader.LANGUAGE, "en-US");
        request.addHeader(RequestHeader.FORWARDED_FOR, "untrusted-client-ip");
        var response = new MockHttpServletResponse();
        new RequestContextFilter(new Json(new ObjectMapper()), true, TestServices.messages())
                .doFilter(
                        request,
                        response,
                        (req, res) -> {
                            var context = RequestContext.from((HttpServletRequest) req);
                            assertThat(context.languageCode()).isEqualTo("en");
                            assertThat(context.signaturePresent()).isTrue();
                            assertThat(context.forwardedFor()).isEqualTo("untrusted-client-ip");
                        });
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader(RequestHeader.TRACE_ID)).isEqualTo("test-value");
    }
}
