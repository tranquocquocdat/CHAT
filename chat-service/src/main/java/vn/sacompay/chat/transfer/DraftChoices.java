package vn.sacompay.chat.transfer;

import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.support.Json;

import java.util.*;

/**
 * Holds only already verified candidates; refs are persisted and validated with the draft version.
 */
final class DraftChoices {
    static void update(TransferDraft d, String field, List<String> values) {
        var choices = new LinkedHashMap<>(Json.map(d.metadata().get("_candidate_choices")));
        if (values.size() > 1) choices.put(field, values);
        else choices.remove(field);
        d.metadata().put("_candidate_choices", choices);
        if (field.equals(d.metadata().get("_option_field"))) {
            d.metadata().remove("_options");
            d.metadata().remove("_option_field");
        }
    }

    static void prepare(TransferDraft d, Fixtures fixtures) {
        if (d.metadata().get("_options") instanceof List<?> current && !current.isEmpty()) return;
        Map<String, Object> choices = Json.map(d.metadata().get("_candidate_choices"));
        if (choices.isEmpty()) return;
        String field =
                List.of("bank", "account_no", "amount").stream()
                        .filter(choices::containsKey)
                        .findFirst()
                        .orElseThrow();
        List<Map<String, Object>> options = new ArrayList<>();
        for (Object item : (List<?>) choices.get(field)) {
            String value = item.toString();
            String label =
                    field.equals("bank")
                            ? fixtures.bankName(value)
                            : field.equals("amount")
                                    ? String.format(
                                            Locale.forLanguageTag("vi-VN"),
                                            "%,d VND",
                                            Long.parseLong(value))
                                    : value;
            options.add(
                    new LinkedHashMap<>(
                            Map.of(
                                    "ref",
                                    Json.id(),
                                    "label",
                                    label,
                                    "detail",
                                    field.equals("amount")
                                            ? "Số tiền đã kiểm chứng"
                                            : field.equals("bank")
                                                    ? "Ngân hàng đã nhận diện"
                                                    : "Số tài khoản đã kiểm chứng",
                                    "value",
                                    value)));
        }
        d.metadata().put("_option_field", field);
        d.metadata().put("_options", options);
    }
}
