package io.marketplace.services.chat.config;

import io.marketplace.services.chat.common.filter.CustomerAuthenticationFilter;
import io.marketplace.services.chat.utils.Json;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.assertThat;
import tools.jackson.databind.json.JsonMapper;

class RuntimeProfileConfigurationTest {
    private ApplicationContextRunner context() {
        return new ApplicationContextRunner()
                .withBean(Json.class, () -> new Json(JsonMapper.shared()))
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
