package io.marketplace.services.chat.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.marketplace.services.chat.common.security.JwtCustomerAuthenticator;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import tools.jackson.databind.json.JsonMapper;

class RuntimeProfileConfigurationTest {
    private ApplicationContextRunner context() {
        return new ApplicationContextRunner()
                .withBean(Json.class, () -> new Json(JsonMapper.shared()))
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(JwtCustomerAuthenticator.class);
    }

    @Test
    void defaultsAreSacompayAndVerifiedJwt() {
        context()
                .withBean(
                        JwtDecoder.class,
                        () ->
                                token -> {
                                    throw new UnsupportedOperationException();
                                })
                .run(
                        ctx -> {
                            assertThat(ctx)
                                    .hasNotFailed()
                                    .hasSingleBean(JwtCustomerAuthenticator.class);
                            assertThat(ctx.getEnvironment().getDefaultProfiles())
                                    .containsExactly("sacompay");
                            assertThat(
                                            ctx.getEnvironment()
                                                    .getProperty("spring.liquibase.change-log"))
                                    .isEqualTo(
                                            "classpath:db/liquibase/changelog/oracle/liquibase-changelog.xml");
                            assertThat(ctx.getEnvironment().getProperty("chat.security.mode"))
                                    .isEqualTo("jwt");
                            assertThat(
                                            ctx.getEnvironment()
                                                    .getProperty(
                                                            "spring.datasource.driver-class-name"))
                                    .isEqualTo("oracle.jdbc.OracleDriver");
                        });
    }

    @Test
    void missingTrustedDecoderFailsFast() {
        context().run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void productionRejectsFixtureMode() {
        context()
                .withPropertyValues("chat.security.mode=demo")
                .run(ctx -> assertThat(ctx).hasFailed());
    }
}
