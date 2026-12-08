package io.marketplace.services.chat.config;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class DatabaseModeConfigurationTest {
    private ApplicationContextRunner context(String profiles) {
        return new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withPropertyValues("spring.profiles.active=" + profiles);
    }

    @Test
    void localProfileIsReadyForH2WithoutEnvironmentVariables() {
        context("local")
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed();
                            assertThat(
                                            ctx.getEnvironment()
                                                    .getProperty(
                                                            "spring.datasource.driver-class-name"))
                                    .isEqualTo("org.h2.Driver");
                            assertThat(ctx.getEnvironment().getProperty("spring.datasource.url"))
                                    .startsWith("jdbc:h2:mem:");
                        });
    }

    @Test
    void h2ModeSelectsOnlyEmbeddedDriverAndMemoryDatabase() {
        context("h2")
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed();
                            assertThat(
                                            ctx.getEnvironment()
                                                    .getProperty(
                                                            "spring.datasource.driver-class-name"))
                                    .isEqualTo("org.h2.Driver");
                            assertThat(ctx.getEnvironment().getProperty("spring.datasource.url"))
                                    .startsWith("jdbc:h2:mem:");
                            assertThat(ctx.getEnvironment().getProperty("spring.datasource.url"))
                                    .contains("MODE=Oracle");
                        });
    }

    @Test
    void oracleModeUsesSuppliedOracleConfigurationEvenWithDebugFixtures() {
        context("debug,oracle")
                .withPropertyValues(
                        "ORACLE_URL=jdbc:oracle:thin:@//db.example:1521/SACOMPAY",
                        "ORACLE_USER=chat_user",
                        "ORACLE_PASSWORD=test-only")
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed();
                            assertThat(
                                            ctx.getEnvironment()
                                                    .getProperty(
                                                            "spring.datasource.driver-class-name"))
                                    .isEqualTo("oracle.jdbc.OracleDriver");
                            assertThat(ctx.getEnvironment().getProperty("spring.datasource.url"))
                                    .isEqualTo("jdbc:oracle:thin:@//db.example:1521/SACOMPAY");
                            assertThat(
                                            ctx.getEnvironment()
                                                    .getProperty("spring.datasource.username"))
                                    .isEqualTo("chat_user");
                            assertThat(
                                            ctx.getEnvironment()
                                                    .getProperty("spring.liquibase.default-schema"))
                                    .isNull();
                        });
    }
}
