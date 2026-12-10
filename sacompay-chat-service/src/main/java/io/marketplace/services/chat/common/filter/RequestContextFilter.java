package io.marketplace.services.chat.common.filter;

import io.marketplace.services.chat.api.request.RequestContext;
import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.RequestHeader;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.ErrorResponses;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.utils.ContextUtils;
import io.marketplace.services.chat.utils.Json;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.jspecify.annotations.NullMarked;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Locale;
import java.util.UUID;

@Component("samiRequestContextFilter")
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
@NullMarked
public class RequestContextFilter extends OncePerRequestFilter {
    private final Json json;
    private final boolean requireMetadata;
    private final MessageService messageService;

    public RequestContextFilter(
            Json json,
            @Value("${chat.headers.require-metadata:false}") boolean requireMetadata,
            MessageService messageService) {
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
        LocaleContext previousLocale = LocaleContextHolder.getLocaleContext();
        RequestContext previousContext = ContextUtils.current();
        try {
            if (request.getAttribute(RequestContext.ATTRIBUTE)
                    instanceof RequestContext suppliedContext) {
                ContextUtils.set(suppliedContext);
            }
            RequestContext context;
            try {
                context = readContext(request);
            } catch (ApiException error) {
                response.setStatus(error.status);
                response.setContentType(ChatProtocol.JSON_UTF8);
                response.getWriter().write(json.write(ErrorResponses.of(error)));
                return;
            }
            request.setAttribute(RequestContext.ATTRIBUTE, context);
            response.setHeader(RequestHeader.TRACE_ID, context.traceId());
            ContextUtils.set(context);
            chain.doFilter(request, response);
        } finally {
            if (previousContext == null) {
                ContextUtils.clear();
            } else {
                ContextUtils.set(previousContext);
            }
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
                .customerId(ContextUtils.customerId())
                .userName(ContextUtils.userName())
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
