package io.marketplace.services.chat.common.security;

import jakarta.servlet.http.*;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;

import java.util.Set;

/** Verify the bearer token before exposing its customerId to application code. */
@Component
@org.springframework.context.annotation.Profile({"local", "demo"})
public class FixtureCustomerAuthenticator implements CustomerAuthenticator {
    private static final Set<String> DEMO_CUSTOMERS =
            Set.of("demo-alice", "demo-bob", "demo-empty", "demo-duplicate");
    private final boolean demo;
    private final String customerIdClaim;
    private final JwtDecoder decoder;

    public FixtureCustomerAuthenticator(
            Environment environment,
            @Value("${chat.security.mode:jwt}") String mode,
            @Value("${chat.security.customer-id-claim:customerId}") String customerIdClaim,
            ObjectProvider<JwtDecoder> decoders) {

        if (!Set.of("demo", "jwt").contains(mode)) {
            throw new IllegalStateException("chat.security.mode must be demo or jwt");
        }
        demo = mode.equals("demo");
        this.customerIdClaim = customerIdClaim;
        if (customerIdClaim.isBlank()) {
            throw new IllegalStateException("customer-id-claim must not be blank");
        }
        if (demo && !environment.acceptsProfiles(Profiles.of("local", "demo"))) {
            throw new IllegalStateException(
                    "Demo customer tokens are restricted to local/demo profiles");
        }
        decoder = demo ? null : decoders.getIfAvailable();
        if (!demo && decoder == null) {
            throw new IllegalStateException(
                    "Configure a trusted JwtDecoder for customer authentication");
        }
    }

    @Override
    public CurrentCustomer authenticate(HttpServletRequest request) {
        CurrentCustomer customer;
        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new IllegalArgumentException();
        }
        String token = authorization.substring(7);
        if (demo) {
            if (LocalAccessToken.TOKEN.equals(token)) {
                customer = new CurrentCustomer(LocalAccessToken.CUSTOMER_ID);
            } else {
                if (!DEMO_CUSTOMERS.contains(token)) {
                    throw new IllegalArgumentException();
                }
                customer = new CurrentCustomer(token);
            }
        } else {
            Jwt jwt = decoder.decode(token);
            Object value = jwt.getClaims().get(customerIdClaim);
            if (!(value instanceof String id) || jwt.getExpiresAt() == null) {
                throw new IllegalArgumentException();
            }
            customer = new CurrentCustomer(id);
        }
        return customer;
    }
}
