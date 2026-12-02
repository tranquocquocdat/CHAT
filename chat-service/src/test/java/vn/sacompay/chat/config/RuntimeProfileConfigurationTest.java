package vn.sacompay.chat.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import vn.sacompay.chat.security.CustomerAuthenticationFilter;

class RuntimeProfileConfigurationTest {
    private ApplicationContextRunner context() {
        return new ApplicationContextRunner()
                .withBean(
                        vn.sacompay.chat.support.Json.class,
                        () ->
                                new vn.sacompay.chat.support.Json(
                                        tools.jackson.databind.json.JsonMapper.shared()))
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(CustomerAuthenticationFilter.class);
    }

    @Test
    void noActiveProfileLoadsLocalAndAllowsDemoAuthentication() {
        context()
                .run(
                        ctx -> {
                            assertThat(ctx)
                                    .hasNotFailed()
                                    .hasSingleBean(CustomerAuthenticationFilter.class);
                            assertThat(ctx.getEnvironment().getActiveProfiles()).isEmpty();
                            assertThat(ctx.getEnvironment().getDefaultProfiles())
                                    .containsExactly("local");
                            assertThat(ctx.getEnvironment().getProperty("chat.ai.provider"))
                                    .isEqualTo("azure");
                        });
    }

    @Test
    void explicitDemoLoadsOracleInsteadOfLocalDatabase() {
        context()
                .withPropertyValues("spring.profiles.active=demo")
                .run(
                        ctx -> {
                            assertThat(ctx)
                                    .hasNotFailed()
                                    .hasSingleBean(CustomerAuthenticationFilter.class);
                            assertThat(
                                            ctx.getEnvironment()
                                                    .getProperty(
                                                            "spring.datasource.driver-class-name"))
                                    .isEqualTo("oracle.jdbc.OracleDriver");
                        });
    }

    @Test
    void unsupportedActiveProfileStillRejectsDemoAuthentication() {
        context()
                .withPropertyValues("spring.profiles.active=production", "chat.security.mode=demo")
                .run(
                        ctx -> {
                            assertThat(ctx).hasFailed();
                            assertThat(ctx.getStartupFailure())
                                    .hasRootCauseInstanceOf(IllegalStateException.class);
                        });
    }
}
