package io.marketplace.services.chat.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class RuntimeProfileConfigurationTest {
    @Test
    void defaultsToSacompayOracleWithoutJwtConfiguration() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed();
                            assertThat(ctx.getEnvironment().getDefaultProfiles())
                                    .containsExactly("sacompay");
                            assertThat(
                                            ctx.getEnvironment()
                                                    .getProperty("spring.liquibase.change-log"))
                                    .isEqualTo(
                                            "classpath:db/liquibase/changelog/oracle/liquibase-changelog.xml");
                            assertThat(
                                            ctx.getEnvironment()
                                                    .getProperty(
                                                            "spring.datasource.driver-class-name"))
                                    .isEqualTo("oracle.jdbc.OracleDriver");
                            assertThat(ctx.getEnvironment().getProperty("chat.security.mode"))
                                    .isNull();
                        });
    }
}
