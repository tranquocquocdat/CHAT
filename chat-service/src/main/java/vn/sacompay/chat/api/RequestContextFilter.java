package vn.sacompay.chat.api;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.sacompay.chat.generated.model.ErrorResponse;
import vn.sacompay.chat.support.ApiException;
import vn.sacompay.chat.support.ChatProtocol;
import vn.sacompay.chat.support.Json;

/** Header presence/format checks are not signature or token verification. */
@Component("samiRequestContextFilter")
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class RequestContextFilter extends OncePerRequestFilter {
    private final Json json;
    private final boolean requireMetadata;

    public RequestContextFilter(
            Json json, @Value("${chat.headers.require-metadata:false}") boolean requireMetadata) {
        this.json = json;
        this.requireMetadata = requireMetadata;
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
        RequestContext context;
        try {
            String language = header(request, RequestHeader.LANGUAGE, 128, requireMetadata);
            language =
                    language == null
                            ? ChatProtocol.LANGUAGE_VI
                            : Locale.forLanguageTag(language).getLanguage();
            if (!ChatProtocol.LANGUAGES.contains(language))
                throw ApiException.bad("X-LanguageCode phải là vi hoặc en.");
            String customerId = header(request, RequestHeader.CUSTOMER_ID, 128, true);
            String trace = header(request, RequestHeader.TRACE_ID, 128, requireMetadata);
            context =
                    new RequestContext(
                            header(request, RequestHeader.REQUEST_TIME, 128, requireMetadata),
                            header(request, RequestHeader.DEVICE_ID, 128, requireMetadata),
                            trace == null ? UUID.randomUUID().toString() : trace,
                            header(request, RequestHeader.NONCE, 128, requireMetadata),
                            header(request, RequestHeader.APP_VERSION, 128, requireMetadata),
                            header(request, RequestHeader.PLATFORM, 128, requireMetadata),
                            language,
                            customerId,
                            header(request, RequestHeader.FORWARDED_FOR, 512, false),
                            header(request, RequestHeader.USER_AGENT, 512, false),
                            header(request, RequestHeader.SIGNATURE, 2048, requireMetadata)
                                    != null);
        } catch (ApiException error) {
            response.setStatus(error.status);
            response.setContentType(ChatProtocol.JSON_UTF8);
            response.getWriter()
                    .write(
                            json.write(
                                    new ErrorResponse(
                                            error.code, error.getMessage(), error.retryable)));
            return;
        }
        request.setAttribute(RequestContext.ATTRIBUTE, context);
        response.setHeader(RequestHeader.TRACE_ID, context.traceId());
        chain.doFilter(request, response);
    }

    private static String header(
            HttpServletRequest request, String name, int limit, boolean required) {
        String value = request.getHeader(name);
        if (value == null || value.isBlank()) {
            if (required) throw ApiException.bad("Thiếu header " + name + ".");
            return null;
        }
        if (value.length() > limit) throw ApiException.bad("Header " + name + " quá dài.");
        return value.trim();
    }
}
