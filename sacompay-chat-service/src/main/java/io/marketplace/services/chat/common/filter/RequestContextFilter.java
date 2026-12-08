package io.marketplace.services.chat.common.filter;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.RequestHeader;
import io.marketplace.services.chat.common.context.RequestContext;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.common.exception.ErrorResponses;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.common.security.CurrentCustomer;
import io.marketplace.services.chat.common.security.CustomerAuthenticator;
import io.marketplace.services.chat.utils.ContextUtils;
import io.marketplace.services.chat.utils.Json;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.security.Principal;
import java.util.Locale;
import java.util.UUID;

@Component("samiRequestContextFilter")
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class RequestContextFilter extends OncePerRequestFilter {
    private final Json json;
    private final CustomerAuthenticator authenticator;

    private final boolean requireMetadata;

    private final MessageService messageService;

    public RequestContextFilter(
            Json json,
            @Value("${chat.headers.require-metadata:false}") boolean requireMetadata,
            MessageService messageService,
            CustomerAuthenticator authenticator) {
        this.authenticator = authenticator;
        this.json = json;
        this.requireMetadata = requireMetadata;
        this.messageService = messageService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/sami/")
                || request.getMethod().equals("OPTIONS");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var previousLocale = LocaleContextHolder.getLocaleContext();
        try {
            RequestContext context;
            CurrentCustomer customer;
            try {
                context = readContext(request);
            } catch (ApiException error) {
                response.setStatus(error.status);
                response.setContentType(ChatProtocol.JSON_UTF8);
                response.getWriter().write(json.write(ErrorResponses.of(error)));
                return;
            }
            try {
                customer = authenticator.authenticate(request);
            } catch (JwtException | IllegalArgumentException error) {
                response.setStatus(401);
                response.setContentType(ChatProtocol.JSON_UTF8);
                response.setHeader("WWW-Authenticate", "Bearer");
                response.getWriter()
                        .write(
                                json.write(
                                        ErrorResponses.of(
                                                ErrorCode.UNAUTHORIZED,
                                                ErrorCode.AUTHENTICATION_REQUIRED,
                                                "Valid access token with customerId required.")));
                return;
            }
            context = context.toBuilder().customerId(customer.customerId()).build();
            request.setAttribute(RequestContext.ATTRIBUTE, context);
            response.setHeader(RequestHeader.TRACE_ID, context.traceId());

            ContextUtils.set(context);

            chain.doFilter(
                    new HttpServletRequestWrapper(request) {
                        @Override
                        public Principal getUserPrincipal() {
                            return customer;
                        }

                        @Override
                        public String getRemoteUser() {
                            return customer.customerId();
                        }

                        @Override
                        public String getAuthType() {
                            return "Bearer";
                        }
                    },
                    response);
        } finally {
            ContextUtils.clear();
            LocaleContextHolder.setLocaleContext(previousLocale);
        }
    }

    private RequestContext readContext(HttpServletRequest request) {
        String language = metadataHeader(request, RequestHeader.LANGUAGE);
        language =
                language == null
                        ? ChatProtocol.LANGUAGE_VI
                        : Locale.forLanguageTag(language).getLanguage();
        if (!ChatProtocol.LANGUAGES.contains(language)) {
            throw ApiException.bad(messageService.getMessage("filter.language_invalid"));
        }

        LocaleContextHolder.setLocale(Locale.forLanguageTag(language));
        String trace = metadataHeader(request, RequestHeader.TRACE_ID);
        return RequestContext.builder()
                .requestTime(metadataHeader(request, RequestHeader.REQUEST_TIME))
                .deviceId(metadataHeader(request, RequestHeader.DEVICE_ID))
                .traceId(trace == null ? UUID.randomUUID().toString() : trace)
                .nonce(metadataHeader(request, RequestHeader.NONCE))
                .appVersion(metadataHeader(request, RequestHeader.APP_VERSION))
                .devicePlatform(metadataHeader(request, RequestHeader.PLATFORM))
                .languageCode(language)
                .forwardedFor(header(request, RequestHeader.FORWARDED_FOR, 512, false))
                .userAgent(header(request, RequestHeader.USER_AGENT, 512, false))
                .signaturePresent(
                        header(request, RequestHeader.SIGNATURE, 2048, requireMetadata) != null)
                .build();
    }

    private String metadataHeader(HttpServletRequest request, String name) {
        return header(request, name, 128, requireMetadata);
    }

    private String header(HttpServletRequest request, String name, int limit, boolean required) {
        String value = request.getHeader(name);
        if (value == null || value.isBlank()) {
            if (required) {
                throw ApiException.bad(messageService.getMessage("filter.header_missing", name));
            }
            return null;
        }
        if (value.length() > limit) {
            throw ApiException.bad(messageService.getMessage("filter.header_too_long", name));
        }
        return value.trim();
    }
}
