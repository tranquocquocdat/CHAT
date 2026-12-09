package io.marketplace.services.chat;

import org.springframework.boot.SpringApplication;

import java.util.Map;

/** IDE-only launcher using test adapters; never packaged in the production JAR. */
public final class LocalChatApplication {
    private LocalChatApplication() {}

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(ChatApplication.class);
        application.setAdditionalProfiles("debug");
        application.setDefaultProperties(Map.of("spring.profiles.active", "local"));
        application.run(args);
    }
}
