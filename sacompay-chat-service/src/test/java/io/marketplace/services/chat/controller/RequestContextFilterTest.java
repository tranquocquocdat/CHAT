package io.marketplace.services.chat.controller;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.TestServices;
import io.marketplace.services.chat.common.constant.RequestHeader;
import io.marketplace.services.chat.common.context.RequestContext;
import io.marketplace.services.chat.common.filter.RequestContextFilter;
import io.marketplace.services.chat.utils.ContextUtils;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.ObjectMapper;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

class RequestContextFilterTest {
    @Test
    void requiredMetadataRejectsMissingHeadersWithoutCallingBusinessCode() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/sami/v1/chats");
        request.setAttribute(
                RequestContext.ATTRIBUTE,
                RequestContext.builder()
                        .customerId("customer-test")
                        .userName("0901234567")
                        .build());
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicInteger calls = new AtomicInteger();
        new RequestContextFilter(new Json(new ObjectMapper()), true, TestServices.messages())
                .doFilter(request, response, (req, res) -> calls.incrementAndGet());
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentAsString()).contains("013.S01.400.07");
        assertThat(calls).hasValue(0);
    }

    @Test
    void acceptsStandardMetadataButDoesNotClaimToVerifySignatureOrIp() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/sami/v1/chats");
        request.setAttribute(
                RequestContext.ATTRIBUTE,
                RequestContext.builder()
                        .customerId("customer-test")
                        .userName("0901234567")
                        .build());
        for (String header :
                new String[] {
                    RequestHeader.REQUEST_TIME,
                    RequestHeader.DEVICE_ID,
                    RequestHeader.TRACE_ID,
                    RequestHeader.NONCE,
                    RequestHeader.APP_VERSION,
                    RequestHeader.PLATFORM,
                    RequestHeader.SIGNATURE
                }) {
            request.addHeader(header, "test-value");
        }
        request.addHeader(RequestHeader.LANGUAGE, "en-US");
        request.addHeader(RequestHeader.FORWARDED_FOR, "untrusted-client-ip");
        MockHttpServletResponse response = new MockHttpServletResponse();
        new RequestContextFilter(new Json(new ObjectMapper()), true, TestServices.messages())
                .doFilter(
                        request,
                        response,
                        (req, res) -> {
                            RequestContext context = ContextUtils.current();
                            assertThat(context.languageCode()).isEqualTo("en");
                            assertThat(context.customerId()).isEqualTo("customer-test");
                            assertThat(ContextUtils.customerId()).isEqualTo("customer-test");
                            assertThat(ContextUtils.userName()).isEqualTo("0901234567");
                            assertThat(ContextUtils.language()).isEqualTo("en");
                            assertThat(context.signaturePresent()).isTrue();
                            assertThat(context.forwardedFor()).isEqualTo("untrusted-client-ip");
                        });
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader(RequestHeader.TRACE_ID)).isEqualTo("test-value");
        assertThat(ContextUtils.current()).isNull();
    }

    @Test
    void clearsContextAndRestoresLocaleWhenBusinessCodeThrows() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/sami/v1/chats");
        request.setAttribute(
                RequestContext.ATTRIBUTE,
                RequestContext.builder()
                        .customerId("customer-test")
                        .userName("0901234567")
                        .build());
        request.addHeader(RequestHeader.LANGUAGE, "en");
        Locale previousLocale = org.springframework.context.i18n.LocaleContextHolder.getLocale();
        RequestContextFilter filter =
                new RequestContextFilter(
                        new Json(new ObjectMapper()), false, TestServices.messages());
        assertThatThrownBy(
                        () ->
                                filter.doFilter(
                                        request,
                                        new MockHttpServletResponse(),
                                        (req, res) -> {
                                            assertThat(ContextUtils.customerId())
                                                    .isEqualTo("customer-test");
                                            throw new IllegalStateException("business failure");
                                        }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(ContextUtils.current()).isNull();
        assertThat(org.springframework.context.i18n.LocaleContextHolder.getLocale())
                .isEqualTo(previousLocale);
        assertThat(ContextUtils.customerId()).isEqualTo("demo-alice");
    }

    @Test
    void callerIdentityHeadersDoNotReplaceMockContext() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/sami/v1/chats");
        request.addHeader("X-CustomerId", "forged");
        request.addHeader("Authorization", "invalid-token");
        new RequestContextFilter(new Json(new ObjectMapper()), false, TestServices.messages())
                .doFilter(
                        request,
                        new MockHttpServletResponse(),
                        (req, res) -> {
                            assertThat(ContextUtils.customerId()).isEqualTo("demo-alice");
                            assertThat(ContextUtils.userName()).isEqualTo("0901234567");
                        });
        assertThat(ContextUtils.current()).isNull();
    }
}
