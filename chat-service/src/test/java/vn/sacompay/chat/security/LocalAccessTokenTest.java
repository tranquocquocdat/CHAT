package vn.sacompay.chat.security;

import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.*;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import vn.sacompay.chat.support.Json;
import static org.assertj.core.api.Assertions.*;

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
                new CustomerAuthenticationFilter(
                        environment,
                        "demo",
                        "customerId",
                        new StaticListableBeanFactory().getBeanProvider(JwtDecoder.class),
                        new Json(tools.jackson.databind.json.JsonMapper.shared()));
        var request = new MockHttpServletRequest("POST", "/sami/v1/chats");
        request.addHeader("Authorization", "Bearer " + LocalAccessToken.TOKEN);
        var chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertThat(
                        CurrentCustomer.customerId(
                                (jakarta.servlet.http.HttpServletRequest) chain.getRequest()))
                .isEqualTo(LocalAccessToken.CUSTOMER_ID);
        var forged = new MockHttpServletRequest("POST", "/sami/v1/chats");
        forged.addHeader("Authorization", "Bearer " + LocalAccessToken.TOKEN + "x");
        var rejected = new MockHttpServletResponse();
        filter.doFilter(forged, rejected, new MockFilterChain());
        assertThat(rejected.getStatus()).isEqualTo(401);
    }
}
