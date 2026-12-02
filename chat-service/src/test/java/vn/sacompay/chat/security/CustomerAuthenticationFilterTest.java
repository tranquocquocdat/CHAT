package vn.sacompay.chat.security;

import java.time.Instant;
import java.security.*;
import java.security.interfaces.*;
import java.util.concurrent.atomic.AtomicReference;
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.*;
import org.springframework.security.oauth2.jwt.*;
import static org.assertj.core.api.Assertions.*;

class CustomerAuthenticationFilterTest {
    private final KeyPair key = key();

    private static KeyPair key() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private String token(KeyPair signer, String claim, Object customerId, Instant expiry)
            throws Exception {
        var claims =
                new JWTClaimsSet.Builder()
                        .issuer("test-issuer")
                        .subject("different-subject")
                        .expirationTime(java.util.Date.from(expiry));
        if (customerId != null) claims.claim(claim, customerId);
        var token = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims.build());
        token.sign(new RSASSASigner((RSAPrivateKey) signer.getPrivate()));
        return token.serialize();
    }

    private CustomerAuthenticationFilter filter(String claim) {
        var decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) key.getPublic()).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("test-issuer"));
        var beans = new StaticListableBeanFactory();
        beans.addBean("decoder", decoder);
        return new CustomerAuthenticationFilter(
                new MockEnvironment(),
                "jwt",
                claim,
                beans.getBeanProvider(JwtDecoder.class),
                new vn.sacompay.chat.support.Json(tools.jackson.databind.json.JsonMapper.shared()));
    }

    @Test
    void usesCustomerIdFromVerifiedTokenAndIgnoresClientIdentityHeader() throws Exception {
        var request = new MockHttpServletRequest("POST", "/sami/v1/chats");
        request.addHeader(
                "Authorization",
                "Bearer "
                        + token(key, "customerId", "customer-001", Instant.now().plusSeconds(300)));
        request.addHeader("X-CustomerId", "attacker");
        request.setUserPrincipal(() -> "attacker");
        var seen = new AtomicReference<String>();
        var response = new MockHttpServletResponse();
        filter("customerId")
                .doFilter(
                        request,
                        response,
                        (req, res) ->
                                seen.set(
                                        CurrentCustomer.customerId(
                                                (jakarta.servlet.http.HttpServletRequest) req)));
        assertThat(seen).hasValue("customer-001");
    }

    @Test
    void rejectsMissingNumericExpiredAndForgedCustomerClaims() throws Exception {
        for (String value :
                java.util.List.of(
                        token(key, "customerId", null, Instant.now().plusSeconds(300)),
                        token(key, "customerId", 123L, Instant.now().plusSeconds(300)),
                        token(key, "customerId", "customer-001", Instant.now().minusSeconds(300)),
                        token(
                                key(),
                                "customerId",
                                "customer-001",
                                Instant.now().plusSeconds(300)))) {
            var request = new MockHttpServletRequest("POST", "/sami/v1/chats");
            request.addHeader("Authorization", "Bearer " + value);
            var response = new MockHttpServletResponse();
            filter("customerId")
                    .doFilter(
                            request,
                            response,
                            (req, res) -> {
                                throw new AssertionError("Invalid token was accepted");
                            });
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }

    @Test
    void supportsConfiguredSubjectClaimWithoutAnImplicitFallback() throws Exception {
        var request = new MockHttpServletRequest("POST", "/sami/v1/chats");
        request.addHeader(
                "Authorization",
                "Bearer "
                        + token(key, "customerId", "customer-001", Instant.now().plusSeconds(300)));
        var seen = new AtomicReference<String>();
        filter("sub")
                .doFilter(
                        request,
                        new MockHttpServletResponse(),
                        (req, res) ->
                                seen.set(
                                        CurrentCustomer.customerId(
                                                (jakarta.servlet.http.HttpServletRequest) req)));
        assertThat(seen).hasValue("different-subject");
    }
}
