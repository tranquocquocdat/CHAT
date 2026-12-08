package io.marketplace.services.chat.controller;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.TestServices;
import io.marketplace.services.chat.common.constant.RequestHeader;
import io.marketplace.services.chat.common.filter.RequestContextFilter;
import io.marketplace.services.chat.utils.ContextUtils;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.atomic.AtomicInteger;

class RequestContextFilterTest {
    @Test
    void requiredMetadataRejectsMissingHeadersWithoutCallingBusinessCode() throws Exception {
        var request = new MockHttpServletRequest("POST", "/sami/v1/chats");
        var response = new MockHttpServletResponse();
        var calls = new AtomicInteger();
        new RequestContextFilter(
                        new Json(new ObjectMapper()),
                        true,
                        TestServices.messages(),
                        req ->
                                new io.marketplace.services.chat.common.security.CurrentCustomer(
                                        "customer-test"))
                .doFilter(request, response, (req, res) -> calls.incrementAndGet());
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentAsString()).contains("013.S01.400.07");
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
                }) {
            request.addHeader(header, "test-value");
        }
        request.addHeader(RequestHeader.LANGUAGE, "en-US");
        request.addHeader(RequestHeader.FORWARDED_FOR, "untrusted-client-ip");
        var response = new MockHttpServletResponse();
        new RequestContextFilter(
                        new Json(new ObjectMapper()),
                        true,
                        TestServices.messages(),
                        req ->
                                new io.marketplace.services.chat.common.security.CurrentCustomer(
                                        "customer-test"))
                .doFilter(
                        request,
                        response,
                        (req, res) -> {
                            var context = ContextUtils.current();
                            assertThat(context.languageCode()).isEqualTo("en");
                            assertThat(context.customerId()).isEqualTo("customer-test");
                            assertThat(ContextUtils.customerId()).isEqualTo("customer-test");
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
        var request = new MockHttpServletRequest("POST", "/sami/v1/chats");
        request.addHeader(RequestHeader.LANGUAGE, "en");
        var previousLocale = org.springframework.context.i18n.LocaleContextHolder.getLocale();
        var filter =
                new RequestContextFilter(
                        new Json(new ObjectMapper()),
                        false,
                        TestServices.messages(),
                        req ->
                                new io.marketplace.services.chat.common.security.CurrentCustomer(
                                        "customer-test"));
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
        assertThatThrownBy(ContextUtils::customerId)
                .isInstanceOf(io.marketplace.services.chat.common.exception.ApiException.class);
    }

    @Test
    void authenticationFailureDoesNotLeaveContextForTheNextRequest() throws Exception {
        var request = new MockHttpServletRequest("POST", "/sami/v1/chats");
        request.addHeader(RequestHeader.LANGUAGE, "en");
        var response = new MockHttpServletResponse();
        new RequestContextFilter(
                        new Json(new ObjectMapper()),
                        false,
                        TestServices.messages(),
                        req -> {
                            throw new IllegalArgumentException("invalid token");
                        })
                .doFilter(
                        request,
                        response,
                        (req, res) -> fail("Unauthenticated request reached business code"));
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(ContextUtils.current()).isNull();
    }
}
