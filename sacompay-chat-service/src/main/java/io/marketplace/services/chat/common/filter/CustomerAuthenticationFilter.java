package io.marketplace.services.chat.common.filter;

import io.marketplace.services.chat.common.constant.ErrorCode;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.context.UserContext;
import io.marketplace.services.chat.common.security.CurrentCustomer;
import io.marketplace.services.chat.common.security.LocalAccessToken;
import io.marketplace.services.chat.mapper.ErrorResponses;
import io.marketplace.services.chat.utils.Json;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.security.Principal;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Verify the bearer token before exposing its customerId to application code. */
@Component
public class CustomerAuthenticationFilter extends OncePerRequestFilter {
    private static final Set<String> DEMO_CUSTOMERS =
            Set.of("demo-alice", "demo-bob", "demo-empty", "demo-duplicate");
    private final boolean demo;
    private final String customerIdClaim;
    private final JwtDecoder decoder;
    private final Json json;

    public CustomerAuthenticationFilter(
            Environment environment,
            @Value("${chat.security.mode:jwt}") String mode,
            @Value("${chat.security.customer-id-claim:customerId}") String customerIdClaim,
            ObjectProvider<JwtDecoder> decoders,
            Json json) {
        this.json = json;
        if (!Set.of("demo", "jwt").contains(mode))
            throw new IllegalStateException("chat.security.mode must be demo or jwt");
        demo = mode.equals("demo");
        this.customerIdClaim = customerIdClaim;
        if (customerIdClaim.isBlank())
            throw new IllegalStateException("customer-id-claim must not be blank");
        if (demo && !environment.acceptsProfiles(Profiles.of("local", "demo")))
            throw new IllegalStateException(
                    "Demo customer tokens are restricted to local/demo profiles");
        decoder = demo ? null : decoders.getIfAvailable();
        if (!demo && decoder == null)
            throw new IllegalStateException(
                    "Configure a trusted JwtDecoder for customer authentication");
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
        CurrentCustomer customer;
        try {
            String authorization = request.getHeader("Authorization");
            if (authorization == null || !authorization.startsWith("Bearer "))
                throw new IllegalArgumentException();
            String token = authorization.substring(7);
            if (demo) {
                if (LocalAccessToken.TOKEN.equals(token)) {
                    customer = new CurrentCustomer(LocalAccessToken.CUSTOMER_ID);
                } else {
                    if (!DEMO_CUSTOMERS.contains(token)) throw new IllegalArgumentException();
                    customer = new CurrentCustomer(token);
                }
            } else {
                Jwt jwt = decoder.decode(token);
                Object value = jwt.getClaims().get(customerIdClaim);
                if (!(value instanceof String id) || jwt.getExpiresAt() == null)
                    throw new IllegalArgumentException();
                customer = new CurrentCustomer(id);
            }
        } catch (JwtException | IllegalArgumentException error) {
            response.setStatus(401);
            response.setContentType(ChatProtocol.JSON_UTF8);
            response.setHeader("WWW-Authenticate", "Bearer");
            response.getWriter()
                    .write(
                            json.write(
                                    ErrorResponses.of(
                                            401,
                                            ErrorCode.AUTHENTICATION_REQUIRED,
                                            "Valid access token with customerId required.")));
            return;
        }
        var context = UserContext.getCurrent();
        if (context != null)
            UserContext.setCurrent(
                    new UserContext(
                            customer.customerId(), context.getLocale(), context.getTimezone()));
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
    }
}
