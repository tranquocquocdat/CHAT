package io.marketplace.services.chat.common.security;

import static org.assertj.core.api.Assertions.*;

import com.nimbusds.jwt.SignedJWT;

import io.marketplace.services.chat.TestServices;
import io.marketplace.services.chat.common.filter.RequestContextFilter;
import io.marketplace.services.chat.utils.Json;

import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.*;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import tools.jackson.databind.json.JsonMapper;

class LocalAccessTokenTest {
    @Test
    void localTokenContainsCustomerIdAndAuthenticatesOnlyItsExactValue() throws Exception {
        assertThat(
                        SignedJWT.parse(LocalAccessToken.TOKEN)
                                .getJWTClaimsSet()
                                .getStringClaim("customerId"))
                .isEqualTo(LocalAccessToken.CUSTOMER_ID);
        var environment = new MockEnvironment();
        environment.setActiveProfiles("local");
        var filter =
                new RequestContextFilter(
                        new Json(JsonMapper.shared()),
                        false,
                        TestServices.messages(),
                        new FixtureCustomerAuthenticator(
                                environment,
                                "demo",
                                "customerId",
                                new StaticListableBeanFactory().getBeanProvider(JwtDecoder.class)));
        var request = new MockHttpServletRequest("POST", "/sami/v1/chats");
        request.addHeader("Authorization", "Bearer " + LocalAccessToken.TOKEN);
        var chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertThat(
                        ((CurrentCustomer)
                                        ((HttpServletRequest) chain.getRequest())
                                                .getUserPrincipal())
                                .customerId())
                .isEqualTo(LocalAccessToken.CUSTOMER_ID);
        var forged = new MockHttpServletRequest("POST", "/sami/v1/chats");
        forged.addHeader("Authorization", "Bearer " + LocalAccessToken.TOKEN + "x");
        var rejected = new MockHttpServletResponse();
        filter.doFilter(forged, rejected, new MockFilterChain());
        assertThat(rejected.getStatus()).isEqualTo(401);
    }
}
