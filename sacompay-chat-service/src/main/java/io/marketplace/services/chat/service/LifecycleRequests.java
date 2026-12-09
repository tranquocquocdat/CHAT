package io.marketplace.services.chat.service;

import io.marketplace.services.chat.common.exception.LocalizedApiException;
import io.marketplace.services.chat.utils.Hashing;
import io.marketplace.services.chat.utils.Json;

import java.util.*;

public final class LifecycleRequests {
    private LifecycleRequests() {}

    public static void validate(String requestId, Integer version) {
        boolean validRequestId;
        try {
            validRequestId =
                    requestId != null && UUID.fromString(requestId).toString().equals(requestId);
        } catch (IllegalArgumentException error) {
            validRequestId = false;
        }
        if (!validRequestId || version == null || version < 1) {
            throw LocalizedApiException.badRequest("wire.uuid_version_required");
        }
    }

    public static String hash(
            Json json, String operation, String chatId, String draft, Object body) {
        return Hashing.sha256(operation + "/" + chatId + "/" + draft + "\n" + json.write(body));
    }
}
