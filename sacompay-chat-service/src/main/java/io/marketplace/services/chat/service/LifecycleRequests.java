package io.marketplace.services.chat.service;

import io.marketplace.services.chat.common.exception.LocalizedApiException;
import io.marketplace.services.chat.utils.Hashing;
import io.marketplace.services.chat.utils.Json;

import java.util.*;

public final class LifecycleRequests {
    private LifecycleRequests() {}

    public static void validate(String id, Integer version) {
        try {
            if (id == null
                    || !UUID.fromString(id).toString().equals(id)
                    || version == null
                    || version < 1) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException error) {
            throw LocalizedApiException.badRequest("wire.uuid_version_required");
        }
    }

    public static String hash(
            Json json, String operation, String chatId, String draft, Object body) {
        return Hashing.sha256(operation + "/" + chatId + "/" + draft + "\n" + json.write(body));
    }
}
