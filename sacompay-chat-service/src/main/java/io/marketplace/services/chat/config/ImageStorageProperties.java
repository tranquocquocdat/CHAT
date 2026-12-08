package io.marketplace.services.chat.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.nio.file.Path;

@ConfigurationProperties(prefix = "chat.storage")
public record ImageStorageProperties(
        @DefaultValue("false") boolean enabled, @DefaultValue(".local/uploads") Path directory) {}
