package io.marketplace.services.chat.service;

import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.utils.Json;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

public final class LifecycleRequests {
    private LifecycleRequests() {}

    public static void validate(String id, Integer version) {
        try {
            if (id == null
                    || !UUID.fromString(id).toString().equals(id)
                    || version == null
                    || version < 1) throw new IllegalArgumentException();
        } catch (IllegalArgumentException error) {
            throw ApiException.bad("A canonical UUID and positive version are required.");
        }
    }

    public static String hash(Json json, String operation, String chat, String draft, Object body) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(
                                            (operation
                                                            + "/"
                                                            + chat
                                                            + "/"
                                                            + draft
                                                            + "\n"
                                                            + json.write(body))
                                                    .getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
