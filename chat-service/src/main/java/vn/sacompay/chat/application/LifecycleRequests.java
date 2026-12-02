package vn.sacompay.chat.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import vn.sacompay.chat.support.*;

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
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
