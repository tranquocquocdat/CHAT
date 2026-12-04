package io.marketplace.services.chat;

import org.springframework.boot.SpringApplication;

/** IDE-only launcher using test adapters; never packaged in the production JAR. */
public final class LocalChatApplication {
    private LocalChatApplication() {}

    public static void main(String[] args) {
        var application = new SpringApplication(ChatApplication.class);
        application.setAdditionalProfiles("local", "debug");
        application.run(args);
    }
}
