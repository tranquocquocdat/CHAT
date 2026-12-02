package io.marketplace.services.chat.config;

import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.context.annotation.*;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;

@Configuration
public class JwtTokenConfiguration {
    @Bean
    @ConditionalOnMissingBean(JwtDecoder.class)
    @ConditionalOnProperty(name = "chat.security.mode", havingValue = "jwt", matchIfMissing = true)
    JwtDecoder customerJwtDecoder(
            @Value("${chat.security.jwt.issuer-uri:}") String issuer,
            @Value("${chat.security.jwt.jwk-set-uri:}") String jwkSetUri,
            @Value("${chat.security.jwt.audience:}") String audience) {
        if (issuer.isBlank())
            throw new IllegalStateException("JWT issuer-uri is required in jwt mode");
        var decoder =
                jwkSetUri.isBlank()
                        ? NimbusJwtDecoder.withIssuerLocation(issuer).build()
                        : NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        List<OAuth2TokenValidator<Jwt>> validators = new ArrayList<>();
        validators.add(JwtValidators.createDefaultWithIssuer(issuer));
        validators.add(new JwtClaimValidator<Instant>("exp", Objects::nonNull));
        if (!audience.isBlank())
            validators.add(
                    new JwtClaimValidator<List<String>>(
                            "aud", values -> values != null && values.contains(audience)));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(validators));
        return decoder;
    }
}
