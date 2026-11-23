package vn.sacompay.chat.transfer;

import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.transfer.TransferUnderstanding.Candidate;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import java.util.*;
import java.util.regex.Pattern;

@Component
@Slf4j
public class TransferProcessor {
    public record Result(
            Map<String, Object> draft,
            String phase,
            List<Map<String, Object>> blocks,
            boolean closeDraft,
            boolean imageFailure) {
        Result(Map<String, Object> draft, String phase, List<Map<String, Object>> blocks) {
            this(draft, phase, blocks, false, false);
        }

        Result(
                Map<String, Object> draft,
                String phase,
                List<Map<String, Object>> blocks,
                boolean closeDraft) {
            this(draft, phase, blocks, closeDraft, false);
        }
    }

    record Verified(String value, boolean ambiguous, List<String> choices) {}

    private final Fixtures fixtures;
    private final AiClient ai;
    private final Json json;
    private final MessageService messageService;

    public TransferProcessor(Fixtures fixtures, AiClient ai, Json json) {
        this(fixtures, ai, json, null);
    }

    @Autowired
    public TransferProcessor(
            Fixtures fixtures, AiClient ai, Json json, MessageService messageService) {
        this.fixtures = fixtures;
        this.ai = ai;
        this.json = json;
        this.messageService = messageService;
    }

    private String message(String code, String fallback) {
        if (messageService == null) return fallback;
        return messageService.getMessage(code, fallback);
    }

    public Result process(
            String owner,
            String turn,
            Map<String, Object> input,
            Map<String, Object> previous,
            VietQrDecoder.Decoded qr) {
        Map<String, Object> draft = previous == null ? null : json.read(json.write(previous));
        List<Map<String, Object>> notices = new ArrayList<>();
        if (draft != null) draft.remove("_was_corrected");
        if (MessageType.ACTION.name().equals(input.get("type"))) {
            Map<String, Object> action = Json.map(input.get("action"));
            DraftActions.validateAction(draft, action);
            if (ActionType.EDIT_DRAFT.name().equals(action.get("type"))) {
                Map<String, Object> changes = Json.map(action.get("changes"));
                draft.remove("_clarify_correction");
                if (changes.containsKey("reference")) draft.remove("_ask_reference");
                if (changes.containsKey("bank_code")) {
                    String code = fixtures.bankCode((String) changes.get("bank_code"));
                    if (code == null) {
                        throw ApiException.bad(
                                message("error.bank_unsupported", "Ngân hàng không được hỗ trợ"));
                    }
                    draft.put("target_bank", bank(code));
                    draft.put("beneficiary_name", null);
                    source(draft, "bank", "selection");
                }
                if (changes.containsKey("account_no")) {
                    draft.put("target_account", changes.get("account_no"));
                    draft.put("beneficiary_name", null);
                    source(draft, "account_no", "selection");
                }
                if (changes.containsKey("amount")) {
                    draft.put("amount", ((Number) changes.get("amount")).longValue());
                    draft.remove("_amount_conflict");
                    source(draft, "amount", "selection");
                }
                if (changes.containsKey("reference")) {
                    draft.put("transfer_content", changes.get("reference"));
                    source(draft, "reference", "selection");
                }
                if (changes.containsKey("source_account_ref")) {
                    var account =
                            fixtures.source(owner, (String) changes.get("source_account_ref"));
                    if (account == null) {
                        throw ApiException.bad(
                                message(
                                        "error.source_account_invalid",
                                        "Tài khoản nguồn không hợp lệ"));
                    }
                    draft.put(
                            "source_account",
                            Map.of("ref", account.get("ref"), "display", account.get("display")));
                    source(draft, "source_account", "selection");
                }
                for (String field : List.of("bank", "account_no", "amount"))
                    if (changes.containsKey(field.equals("bank") ? "bank_code" : field))
                        DraftChoices.update(draft, field, List.of());
                if (changes.containsKey("bank_code") || changes.containsKey("account_no")) {
                    draft.put("_origin", "text");
                    draft.remove("_options");
                    draft.remove("_option_field");
                }
                draft.put("_was_corrected", true);
                resolveRecipient(owner, draft, notices);
                return finish(owner, draft, notices);
            }
            String field = (String) draft.get("_option_field");
            for (Object o : (List<?>) draft.get("_options")) {
                Map<String, Object> option = Json.map(o);
                if (Objects.equals(action.get("option_ref"), option.get("ref"))) {
                    if (field == null) {
                        setRecipient(
                                draft,
                                new Fixtures.Recipient(
                                        (String) option.get("bank"),
                                        (String) option.get("account"),
                                        (String) option.get("name")));
                        draft.put("_origin", "beneficiary");
                    } else {
                        String value = (String) option.get("value");
                        if (field.equals("bank")) {
                            draft.put("target_bank", bank(value));
                            draft.put("beneficiary_name", null);
                        } else if (field.equals("account_no")) {
                            draft.put("target_account", value);
                            draft.put("beneficiary_name", null);
                        } else {
                            draft.put("amount", Long.parseLong(value));
                            draft.remove("_amount_conflict");
                        }
                        source(draft, field, "selection");
                        DraftChoices.update(draft, field, List.of());
                    }
                }
            }
            draft.remove("_options");
            draft.remove("_option_field");
            resolveRecipient(owner, draft, notices);
            return finish(owner, draft, notices);
        }
        String text = Objects.toString(input.get("text"), "");
        boolean skipAi = qr != null && text.isBlank();
        AiClient.Answer answer = skipAi ? null : ai.understand(turn, input, draft, qr);
        if (answer != null && answer.failed()) {
            String errorCode =
                    input.get("image") == null
                            ? "TB-94"
                            : Set.of("AI_BAD_REQUEST", "AI_UNAUTHORIZED", "AI_OUTPUT_INVALID")
                                            .contains(answer.error())
                                    ? "TB-94"
                                    : "AI_IMAGE_TOO_LARGE".equals(answer.error())
                                            ? "TB-07"
                                            : "TB-12";
            Map<String, Object> warning = ChatCopy.notice(errorCode, "warning");
            warning.put("code", answer.error());
            notices.add(warning);
            if (qr == null) return render(draft, notices);
        }
        TransferUnderstanding output =
                answer == null || answer.failed()
                        ? null
                        : AiUnderstandingMapper.toModel(answer.body());
        boolean imageAttack =
                output != null
                        && output.promptAttack()
                        && (output.safety() != null && "image".equals(output.safety().location()));
        if (output != null && output.promptAttack() && !imageAttack) {
            notices.add(
                    notice(
                            "UNSAFE_INPUT",
                            "Không thể xử lý nội dung này. Hãy nhập lại yêu cầu chuyển tiền."));
            return render(draft, notices);
        }
        if (output != null
                && input.get("image") != null
                && qr == null
                && Set.of("TIMEOUT", "ERROR").contains(output.imageStatus())) {
            notices.add(ChatCopy.notice("TB-12", "warning"));
            return render(draft, notices);
        }
        Set<String> rejected =
                draft != null && qr == null && output != null
                        ? Objections.detect(text, output)
                        : Set.of();
        if (!rejected.isEmpty()) {
            var updatedFields = new LinkedHashMap<>(output.fields());
            for (String field : rejected) {
                String key =
                        switch (field) {
                            case "bank" -> "target_bank";
                            case "account_no" -> "target_account";
                            case "reference" -> "transfer_content";
                            default -> field;
                        };
                Object old = draft.get(key);
                String oldValue =
                        field.equals("bank")
                                ? Objects.toString(Json.map(old).get("code"), "")
                                : Objects.toString(old, "");
                List<Candidate> candidates = output.candidates(field);
                if (!candidates.isEmpty()) {
                    List<Candidate> kept = new ArrayList<>();
                    for (Candidate c : candidates) {
                        String value =
                                field.equals("bank")
                                        ? Objects.toString(fixtures.bankCode(c.textValue()), "")
                                        : c.textValue();
                        if (!oldValue.equals(value)
                                && !Objections.rejectedMention(
                                        text, field, Objects.toString(c.evidence(), "")))
                            kept.add(c);
                    }
                    updatedFields.put(field, List.copyOf(kept));
                }
            }
            output = output.withFields(updatedFields);
            Objections.clear(draft, rejected);
        }
        boolean transfer =
                !rejected.isEmpty()
                        || qr != null
                        || (output != null
                                && Objects.toString(output.intent(), "")
                                        .equals("transfer.domestic"));
        if (!transfer) {
            if (notices.isEmpty()) {
                notices.add(ChatCopy.text(input.get("image") != null ? "TB-10" : "TB-91"));
            }
            var shown = render(draft, notices);
            return new Result(shown.draft(), ChatPhase.CHAT.name(), shown.blocks());
        }
        if (rejected.isEmpty()
                && qr == null
                && output != null
                && (Objects.toString(output.relation(), "").equals("other")
                        || Objects.toString(output.changeType(), "").equals("none")))
            return render(draft, notices);
        if (output != null && Objects.toString(output.changeType(), "").equals("cancel")) {
            if (CancellationIntent.matches(text)) {
                return new Result(
                        null,
                        ChatPhase.CHAT.name(),
                        new ArrayList<>(List.of(ChatCopy.text("TB-34"))),
                        true);
            }
            return render(draft, notices);
        }
        if (draft == null
                || rejected.isEmpty()
                        && output != null
                        && (Objects.toString(output.relation(), "").equals("new")
                                || Objects.toString(output.changeType(), "")
                                        .equals("new_recipient"))
                || qr != null && DraftStatus.PENDING_CONFIRM.name().equals(draft.get("status"))) {
            draft = newDraft();
        }
        if (qr != null) {
            draft.put("target_bank", bank(qr.bank()));
            draft.put("target_account", qr.account());
            draft.put("beneficiary_name", null);
            draft.remove("_options");
            draft.remove("_option_field");
            draft.remove("_candidate_choices");
            draft.put("_origin", "qr");
            source(draft, "bank", "qr");
            source(draft, "account_no", "qr");
            if (qr.amount() != null) {
                draft.put("amount", qr.amount());
                source(draft, "amount", "qr");
            }
            if (qr.reference() != null) {
                draft.put("transfer_content", qr.reference());
                source(draft, "reference", "qr");
            }
        }
        if (output != null) {
            var fields = output.fields();
            var evidenceOutput = output;
            if (input.get("image") == null || imageAttack)
                evidenceOutput = evidenceOutput.withoutImage();
            Verified
                    bankField =
                            one(
                                    fields.getOrDefault("bank", List.of()),
                                    text,
                                    evidenceOutput,
                                    "bank",
                                    notices),
                    accountField =
                            one(
                                    fields.getOrDefault("account_no", List.of()),
                                    text,
                                    evidenceOutput,
                                    "account_no",
                                    notices),
                    referenceField =
                            one(
                                    fields.getOrDefault("reference", List.of()),
                                    text,
                                    evidenceOutput,
                                    "reference",
                                    notices),
                    amountField =
                            one(
                                    fields.getOrDefault("amount", List.of()),
                                    text,
                                    evidenceOutput,
                                    "amount",
                                    notices);
            String bank = bankField.value(),
                    account = accountField.value(),
                    reference = referenceField.value(),
                    amount = amountField.value();
            if (bank != null || account != null || reference != null || amount != null) {
                draft.remove("_clarify_correction");
                if (Objects.toString(output.changeType(), "").equals("correction"))
                    draft.put("_was_corrected", true);
            }
            for (var entry :
                    Map.of("bank", bankField, "account_no", accountField, "amount", amountField)
                            .entrySet()) {
                if ((qr == null || entry.getKey().equals("amount"))
                        && (entry.getValue().ambiguous() || entry.getValue().value() != null))
                    DraftChoices.update(draft, entry.getKey(), entry.getValue().choices());
            }
            if (amountField.ambiguous()) draft.put("amount", null);
            if (referenceField.ambiguous()) draft.put("transfer_content", null);
            if (qr == null) {
                if ((bank != null
                                || account != null
                                || bankField.ambiguous()
                                || accountField.ambiguous())
                        && draft.get("_option_field") == null) draft.remove("_options");
                if (bank == null
                        && notices.stream()
                                .anyMatch(n -> "DEMO-UNSUPPORTED-BANK".equals(n.get("tb_code")))) {
                    draft.put("target_bank", null);
                    draft.put("beneficiary_name", null);
                }
                if (bankField.ambiguous()) {
                    draft.put("target_bank", null);
                    draft.put("beneficiary_name", null);
                }
                if (accountField.ambiguous()) {
                    draft.put("target_account", null);
                    draft.put("beneficiary_name", null);
                }
                if (bank != null) {
                    draft.put("target_bank", bank(bank));
                    draft.put("beneficiary_name", null);
                    draft.put("_origin", "text");
                    source(draft, "bank", origin(fields.getOrDefault("bank", List.of())));
                }
                if (account != null) {
                    draft.put("target_account", account);
                    draft.put("beneficiary_name", null);
                    draft.put("_origin", "text");
                    source(
                            draft,
                            "account_no",
                            origin(fields.getOrDefault("account_no", List.of())));
                }
            }
            if (reference != null) {
                draft.put("transfer_content", reference);
                draft.remove("_ask_reference");
                source(draft, "reference", origin(fields.getOrDefault("reference", List.of())));
            }
            if (amount != null) {
                long value = Long.parseLong(amount);
                if (qr != null && qr.amount() != null && qr.amount() != value) {
                    draft.put("amount", null);
                    draft.put("_amount_conflict", true);
                    notices.add(
                            notice(
                                    "AMOUNT_CONFLICT",
                                    "Số tiền trong ảnh và tin nhắn khác nhau. Bạn hãy nhập lại số tiền muốn chuyển."));
                } else {
                    draft.put("amount", value);
                    draft.remove("_amount_conflict");
                    source(draft, "amount", origin(fields.getOrDefault("amount", List.of())));
                }
            }
            if (rejected.isEmpty()
                    && qr == null
                    && fields.getOrDefault("bank", List.of()).size() == 0
                    && fields.getOrDefault("account_no", List.of()).size() == 0
                    && fixtures.mentionsSavedAlias(text)) {
                List<Fixtures.Recipient> choices = fixtures.matchingRecipients(owner, text);
                if (choices.size() == 1) {
                    setRecipient(draft, choices.getFirst());
                    draft.put("_origin", "beneficiary");
                    source(draft, "bank", "beneficiary");
                    source(draft, "account_no", "beneficiary");
                } else if (choices.isEmpty())
                    notices.add(ChatCopy.notice("DEMO-CONTACT-NOT-FOUND", "info"));
                else if (choices.size() > 1) {
                    List<Map<String, Object>> options = new ArrayList<>();
                    for (Fixtures.Recipient r : choices) {
                        Map<String, Object> o = new LinkedHashMap<>();
                        o.put("ref", Json.id());
                        o.put("label", r.name());
                        o.put("detail", fixtures.bankName(r.bank()) + " • " + r.account());
                        o.put("bank", r.bank());
                        o.put("account", r.account());
                        o.put("name", r.name());
                        options.add(o);
                    }
                    draft.put("_options", options);
                    draft.remove("_option_field");
                    draft.put("target_bank", null);
                    draft.put("target_account", null);
                    draft.put("beneficiary_name", null);
                }
            }
            if (input.get("image") != null && qr == null) {
                String status = output.imageStatus();
                if (!status.equals("OK"))
                    notices.add(
                            notice(
                                    "IMAGE_UNREADABLE",
                                    "Ảnh chưa cung cấp thông tin chuyển tiền đã kiểm chứng. Bạn có thể gửi VietQR rõ nét."));
            }
        }
        resolveRecipient(owner, draft, notices);
        return finish(owner, draft, notices);
    }

    Result finish(String owner, Map<String, Object> draft, List<Map<String, Object>> notices) {
        if (draft != null
                && DraftStatus.RISK.name().equals(DraftPolicy.evaluate(owner, draft, fixtures))) {
            return new Result(
                    null,
                    ChatPhase.CHAT.name(),
                    new ArrayList<>(List.of(ChatCopy.notice("TB-NEW-SAFE", "danger"))),
                    true);
        }
        return render(draft, notices);
    }

    public void validateEdit(String owner, Map<String, Object> changes) {
        DraftActions.validateChanges(changes);
        if (changes.containsKey("bank_code")
                && fixtures.bankCode((String) changes.get("bank_code")) == null) {
            throw ApiException.bad(
                    message("error.bank_unsupported", "Ngân hàng không được hỗ trợ"));
        }
        if (changes.containsKey("source_account_ref")
                && fixtures.source(owner, (String) changes.get("source_account_ref")) == null) {
            throw ApiException.bad(
                    message("error.source_account_invalid", "Tài khoản nguồn không hợp lệ"));
        }
    }

    void resolveRecipient(
            String owner, Map<String, Object> draft, List<Map<String, Object>> notices) {
        if (draft.get("target_bank") != null && draft.get("target_account") != null) {
            Fixtures.Recipient recipient =
                    fixtures.lookup(
                            (String) Json.map(draft.get("target_bank")).get("code"),
                            (String) draft.get("target_account"));
            if (recipient != null) {
                draft.put("beneficiary_name", recipient.name());
                draft.put(
                        "_recipient_in_contacts",
                        fixtures.isSaved(owner, recipient.bank(), recipient.account()));
                if (draft.get("_option_field") == null) draft.remove("_options");
            } else draft.put("beneficiary_name", null);
        }
    }

    static void source(Map<String, Object> draft, String field, String source) {
        var sources = new LinkedHashMap<>(Json.map(draft.get("sources")));
        sources.put(field, source);
        draft.put("sources", sources);
    }

    static String origin(List<Candidate> candidates) {
        return !candidates.isEmpty() ? Objects.toString(candidates.get(0).from(), "text") : "text";
    }

    /**
     * Only verified distinct values count. Differing verified candidates never silently select one.
     */
    Verified one(
            List<Candidate> candidates,
            String text,
            TransferUnderstanding output,
            String field,
            List<Map<String, Object>> notices) {
        if (candidates == null) return new Verified(null, false, List.of());
        Set<String> values = new LinkedHashSet<>();
        for (Candidate c : candidates) {
            if (c == null || c.value() == null || c.evidence() == null || c.from() == null)
                continue;
            String evidence = Objects.toString(c.evidence(), "");
            String origin = c.from();
            String source;
            if (origin.equals("text")) source = text;
            else if (origin.equals("image") && output.imageStatus().equals("OK"))
                source =
                        output.imageDescription()
                                .replaceAll("(?m)^\\s*\\[QR[^\\r\\n]*", "")
                                .replaceAll("(?m)^.*\\[không đọc rõ\\].*$", "");
            else continue;
            if (evidence.isBlank() || !source.contains(evidence)) continue;
            Object value = c.value();
            if (field.equals("amount")) {
                var amount = AmountParser.evidenceAmount(evidence);
                if (c.amountValue() != null
                        && amount.isPresent()
                        && amount.getAsLong() == c.amountValue())
                    values.add(Long.toString(c.amountValue()));
            } else if (!(value instanceof String)) continue;
            else if (field.equals("bank")) {
                String a = fixtures.bankCode(c.textValue()), b = fixtures.bankCode(evidence);
                if (a != null && a.equals(b)) values.add(a);
                else if (fixtures.verifiedUnsupportedBank(c.textValue(), evidence))
                    notices.add(ChatCopy.notice("DEMO-UNSUPPORTED-BANK", "warning"));
            } else if (field.equals("account_no")) {
                String account = evidence.replaceAll("[\\s-]", "");
                if (AccountIdentifier.valid(account) && account.equals(c.textValue()))
                    values.add(account);
            } else if (c.textValue().equals(evidence) && evidence.length() <= 190)
                values.add(evidence);
        }
        if (values.size() > 1) {
            notices.add(
                    notice(
                            "MULTIPLE_CANDIDATES",
                            "Có nhiều giá trị cho "
                                    + field
                                    + ". Quý khách vui lòng chọn một giá trị."));
            return new Verified(null, true, List.copyOf(values));
        }
        return new Verified(
                values.isEmpty() ? null : values.iterator().next(), false, List.copyOf(values));
    }

    Map<String, Object> newDraft() {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("draft_id", Json.id());
        d.put("version", 1);
        d.put("status", DraftStatus.PENDING_INPUT.name());
        d.put("source_account", Map.of("ref", "source-demo", "display", "SacomPay •• 6789"));
        d.put("target_bank", null);
        d.put("target_account", null);
        d.put("beneficiary_name", null);
        d.put("amount", null);
        d.put("transfer_content", null);
        return d;
    }

    Map<String, Object> bank(String code) {
        return Map.of("code", code, "name", Objects.toString(fixtures.bankName(code), code));
    }

    void setRecipient(Map<String, Object> d, Fixtures.Recipient r) {
        d.put("target_bank", bank(r.bank()));
        d.put("target_account", r.account());
        d.put("beneficiary_name", r.name());
        source(d, "bank", "beneficiary");
        source(d, "account_no", "beneficiary");
    }

    public static Map<String, Object> notice(String code, String text) {
        return Map.of("type", "notice", "code", code, "content", text);
    }

    public Result render(Map<String, Object> d, List<Map<String, Object>> blocks) {
        if (d != null) DraftChoices.prepare(d, fixtures);
        Result result = DraftPresenter.present(d, blocks);
        if (d != null) d.remove("_was_corrected");
        return result;
    }
}
