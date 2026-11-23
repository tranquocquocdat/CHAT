package vn.sacompay.chat.transfer;

import java.util.*;
import vn.sacompay.chat.support.Json;

/** Typed business access to the persisted JSON document, without a second DTO or JSON roundtrip. */
public final class TransferDraft {
    private final Map<String, Object> document;

    private TransferDraft(Map<String, Object> document) {
        this.document = document;
    }

    static TransferDraft create() {
        var document = new LinkedHashMap<String, Object>();
        document.put("draft_id", Json.id());
        document.put("version", 1);
        document.put("status", "PENDING_INPUT");
        document.put("source_account", Map.of("ref", "source-demo", "display", "SacomPay •• 6789"));
        for (String field :
                List.of(
                        "target_bank",
                        "target_account",
                        "beneficiary_name",
                        "amount",
                        "transfer_content")) document.put(field, null);
        return new TransferDraft(document);
    }

    public static TransferDraft copyOf(Map<String, Object> document) {
        return document == null ? null : new TransferDraft(copyMap(document));
    }

    /** Used when the caller already owns this mutable document. */
    static TransferDraft wrap(Map<String, Object> document) {
        return document == null ? null : new TransferDraft(document);
    }

    public String id() {
        return (String) document.get("draft_id");
    }

    public int version() {
        return ((Number) document.get("version")).intValue();
    }

    public String status() {
        return (String) document.get("status");
    }

    public void status(String value) {
        document.put("status", value);
    }

    public Map<String, Object> bank() {
        return nullableMap("target_bank");
    }

    public void bank(Map<String, Object> value) {
        document.put("target_bank", value);
    }

    public String bankCode() {
        return bank() == null ? null : (String) bank().get("code");
    }

    public String account() {
        return (String) document.get("target_account");
    }

    public void account(String value) {
        document.put("target_account", value);
    }

    public String beneficiaryName() {
        return (String) document.get("beneficiary_name");
    }

    public void beneficiaryName(String value) {
        document.put("beneficiary_name", value);
    }

    public Long amount() {
        return document.get("amount") instanceof Number value ? value.longValue() : null;
    }

    public void amount(Long value) {
        document.put("amount", value);
    }

    public String reference() {
        return (String) document.get("transfer_content");
    }

    public void reference(String value) {
        document.put("transfer_content", value);
    }

    public Map<String, Object> sourceAccount() {
        return nullableMap("source_account");
    }

    public void sourceAccount(Map<String, Object> value) {
        document.put("source_account", value);
    }

    /** Optional workflow metadata keeps its existing persisted names for replay compatibility. */
    Map<String, Object> metadata() {
        return document;
    }

    /** Read-only view for existing AI request/action boundary code; no conversion or copy. */
    Map<String, Object> view() {
        return Collections.unmodifiableMap(document);
    }

    public Map<String, Object> snapshot() {
        return copyMap(document);
    }

    Object field(String key) {
        return document.get(key);
    }

    void clearField(String key) {
        switch (key) {
            case "target_bank" -> bank(null);
            case "target_account" -> account(null);
            case "amount" -> amount(null);
            case "transfer_content" -> reference(null);
            default -> throw new IllegalArgumentException("Unsupported draft field: " + key);
        }
    }

    private Map<String, Object> nullableMap(String key) {
        return document.get(key) instanceof Map ? Json.map(document.get(key)) : null;
    }

    private static Map<String, Object> copyMap(Map<String, Object> source) {
        var copy = new LinkedHashMap<String, Object>();
        source.forEach((key, value) -> copy.put(key, copyValue(value)));
        return copy;
    }

    private static Object copyValue(Object value) {
        if (value instanceof Map<?, ?>) return copyMap(Json.map(value));
        if (value instanceof List<?> items) {
            var copy = new ArrayList<Object>();
            items.forEach(item -> copy.add(copyValue(item)));
            return copy;
        }
        return value;
    }
}
