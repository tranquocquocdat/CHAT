package vn.sacompay.chat.message;

import java.util.*;

/** Basic client view, separate from the richer state used to validate transfers. */
public final class BasicChatPayload {
    private BasicChatPayload() {}

    private static final Set<String> DRAFT_FIELDS =
            Set.of(
                    "draft_id",
                    "version",
                    "status",
                    "source_account",
                    "target_bank",
                    "target_account",
                    "beneficiary_name",
                    "amount",
                    "transfer_content",
                    "missing_fields");
    private static final Set<String> TOPUP_FIELDS =
            Set.of(
                    "draft_id",
                    "version",
                    "status",
                    "task_type",
                    "phone_number",
                    "provider_code",
                    "provider_name",
                    "amount",
                    "source_account",
                    "fee",
                    "total_amount",
                    "missing_fields");

    @SuppressWarnings("unchecked")
    public static Map<String, Object> project(Map<String, Object> value) {
        return (Map<String, Object>) copy(value);
    }

    private static Object copy(Object value) {
        if (value instanceof Map<?, ?> map) {
            boolean draft = map.containsKey("draft_id") && map.containsKey("missing_fields");
            Set<String> allowed =
                    "mobile.topup".equals(map.get("task_type")) ? TOPUP_FIELDS : DRAFT_FIELDS;
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach(
                    (key, item) -> {
                        String field = (String) key;
                        if (!draft || allowed.contains(field)) result.put(field, copy(item));
                    });
            return result;
        }
        if (value instanceof List<?> list)
            return list.stream()
                    .filter(item -> !isRetiredNotice(item))
                    .map(BasicChatPayload::copy)
                    .toList();
        return value;
    }

    /** Drop the retired block on read as well, without rewriting old persisted messages. */
    private static boolean isRetiredNotice(Object value) {
        return value instanceof Map<?, ?> block
                && "notice".equals(block.get("type"))
                && ("TB-30".equals(block.get("tb_code")) || "TB-30".equals(block.get("code")));
    }
}
