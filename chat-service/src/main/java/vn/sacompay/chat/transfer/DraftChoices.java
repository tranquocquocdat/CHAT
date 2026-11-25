package vn.sacompay.chat.transfer;

import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.support.Json;

import java.util.*;

/** Holds already verified candidates and stable refs scoped to the current draft version. */
final class DraftChoices {
    static void update(TransferDraft draft, String field, List<String> values) {
        draft.candidateChoices(draft.candidateChoices().with(field, values));
        if (field.equals(draft.optionField())) draft.clearOptions();
    }

    static void prepare(TransferDraft draft, Fixtures fixtures) {
        if (!draft.options().isEmpty()) return;
        String field =
                List.of("bank", "account_no", "amount").stream()
                        .filter(f -> !draft.candidateChoices().values(f).isEmpty())
                        .findFirst()
                        .orElse(null);
        if (field == null) return;
        List<DraftOption> options = new ArrayList<>();
        for (String value : draft.candidateChoices().values(field)) {
            String label =
                    switch (field) {
                        case "bank" -> fixtures.bankName(value);
                        case "amount" ->
                                String.format(
                                        Locale.forLanguageTag("vi-VN"),
                                        "%,d VND",
                                        Long.parseLong(value));
                        default -> value;
                    };
            String detail =
                    switch (field) {
                        case "amount" -> "Số tiền đã kiểm chứng";
                        case "bank" -> "Ngân hàng đã nhận diện";
                        default -> "Số tài khoản đã kiểm chứng";
                    };
            options.add(new DraftOption(Json.id(), label, detail, value, null, null, null));
        }
        draft.optionField(field);
        draft.options(List.copyOf(options));
    }
}
