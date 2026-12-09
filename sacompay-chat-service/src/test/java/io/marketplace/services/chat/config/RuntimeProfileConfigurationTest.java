package io.marketplace.services.chat.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class RuntimeProfileConfigurationTest {
    @Test
    void defaultsToLocalH2WithoutJwtConfiguration() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed();
                            assertThat(ctx.getEnvironment().getDefaultProfiles())
                                    .containsExactly("local");
                            assertThat(
                                            ctx.getEnvironment()
                                                    .getProperty("spring.liquibase.change-log"))
                                    .isEqualTo(
                                            "classpath:db/liquibase/changelog/liquibase-changelog.xml");
                            assertThat(
                                            ctx.getEnvironment()
                                                    .getProperty(
                                                            "spring.datasource.driver-class-name"))
                                    .isEqualTo("org.h2.Driver");
                            assertThat(ctx.getEnvironment().getProperty("chat.security.mode"))
                                    .isNull();
                        });
    }
}
