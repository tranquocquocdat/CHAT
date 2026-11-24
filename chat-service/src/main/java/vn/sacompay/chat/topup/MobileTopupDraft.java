package vn.sacompay.chat.topup;

import lombok.Builder;

import vn.sacompay.chat.support.Json;

import java.util.Map;

/** Only verified editable inputs; presentation and eligibility are recalculated each turn. */
@Builder(toBuilder = true)
public record MobileTopupDraft(
        String draftId, int version, String phoneNumber, Long amount, SourceAccount sourceAccount) {
    public record SourceAccount(String ref, String display) {
        public static SourceAccount from(Map<String, Object> value) {
            return value.get("ref") instanceof String ref
                            && value.get("display") instanceof String display
                    ? new SourceAccount(ref, display)
                    : null;
        }

        public Map<String, Object> view() {
            return Map.of("ref", ref, "display", display);
        }
    }

    static MobileTopupDraft from(Map<String, Object> document) {
        return new MobileTopupDraft(
                (String) document.get("draft_id"),
                ((Number) document.get("version")).intValue(),
                (String) document.get("phone_number"),
                document.get("amount") instanceof Number n ? n.longValue() : null,
                SourceAccount.from(Json.map(document.get("source_account"))));
    }
}
