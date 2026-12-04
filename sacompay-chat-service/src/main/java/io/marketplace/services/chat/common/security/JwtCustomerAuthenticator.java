package io.marketplace.services.chat.common.security;

import jakarta.servlet.http.*;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;

/** Verify the bearer token before exposing its customerId to application code. */
@Component
@org.springframework.context.annotation.Profile("!local & !demo")
public class JwtCustomerAuthenticator implements CustomerAuthenticator {

    private final String customerIdClaim;
    private final JwtDecoder decoder;

    public JwtCustomerAuthenticator(
            @Value("${chat.security.mode:jwt}") String mode,
            @Value("${chat.security.customer-id-claim:customerId}") String customerIdClaim,
            ObjectProvider<JwtDecoder> decoders) {

        if (!"jwt".equals(mode))
            throw new IllegalStateException("Only verified JWT authentication is supported");
        this.customerIdClaim = customerIdClaim;
        if (customerIdClaim.isBlank())
            throw new IllegalStateException("customer-id-claim must not be blank");
        decoder = decoders.getIfAvailable();
        if (decoder == null)
            throw new IllegalStateException(
                    "Configure a trusted JwtDecoder for customer authentication");
    }

    @Override
    public CurrentCustomer authenticate(HttpServletRequest request) {
        CurrentCustomer customer;
        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer "))
            throw new IllegalArgumentException();
        String token = authorization.substring(7);
        Jwt jwt = decoder.decode(token);
        Object value = jwt.getClaims().get(customerIdClaim);
        if (!(value instanceof String id) || jwt.getExpiresAt() == null)
            throw new IllegalArgumentException();
        customer = new CurrentCustomer(id);
        return customer;
    }
}
