package vn.sacompay.chat.transfer;

import vn.sacompay.chat.ai.dto.UnderstandResponse;

import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.ai.dto.UnderstandResponse.Candidate;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import java.util.*;
import vn.sacompay.chat.transfer.CandidateVerifier.Verified;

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

    private final Fixtures fixtures;
    private final AiClient ai;
    private final MessageService messageService;

    public TransferProcessor(Fixtures fixtures, AiClient ai) {
        this(fixtures, ai, null);
    }

    @Autowired
    public TransferProcessor(Fixtures fixtures, AiClient ai, MessageService messageService) {
        this.fixtures = fixtures;
        this.ai = ai;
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
        TransferDraft draft = TransferDraft.copyOf(previous);
        List<Map<String, Object>> notices = new ArrayList<>();
        if (draft != null) draft.metadata().remove("_was_corrected");
        if (MessageType.ACTION.name().equals(input.get("type")))
            return processAction(owner, input, draft, notices);
        String text = Objects.toString(input.get("text"), "");
        AiClient.Answer answer =
                ai.understand(turn, input, draft == null ? null : draft.view(), qr);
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
            if (qr == null) return renderDraft(draft, notices);
        }
        UnderstandResponse output = answer == null || answer.failed() ? null : answer.body();
        boolean imageAttack =
                output != null
                        && output.promptAttack()
                        && (output.safety() != null && "image".equals(output.safety().location()));
        if (output != null && output.promptAttack() && !imageAttack) {
            notices.add(
                    notice(
                            "UNSAFE_INPUT",
                            "Không thể xử lý nội dung này. Hãy nhập lại yêu cầu chuyển tiền."));
            return renderDraft(draft, notices);
        }
        if (output != null
                && input.get("image") != null
                && qr == null
                && Set.of("TIMEOUT", "ERROR").contains(output.imageStatus())) {
            notices.add(ChatCopy.notice("TB-12", "warning"));
            return renderDraft(draft, notices);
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
                Object old = draft.field(key);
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
            var shown = renderDraft(draft, notices);
            return new Result(shown.draft(), ChatPhase.CHAT.name(), shown.blocks());
        }
        if (rejected.isEmpty()
                && qr == null
                && output != null
                && (Objects.toString(output.relation(), "").equals("other")
                        || Objects.toString(output.change_type(), "").equals("none")))
            return renderDraft(draft, notices);
        if (output != null && Objects.toString(output.change_type(), "").equals("cancel")) {
            if (CancellationIntent.matches(text)) {
                return new Result(
                        null,
                        ChatPhase.CHAT.name(),
                        new ArrayList<>(List.of(ChatCopy.text("TB-34"))),
                        true);
            }
            return renderDraft(draft, notices);
        }
        if (draft == null
                || rejected.isEmpty()
                        && output != null
                        && (Objects.toString(output.relation(), "").equals("new")
                                || Objects.toString(output.change_type(), "")
                                        .equals("new_recipient"))
                || qr != null && DraftStatus.PENDING_CONFIRM.name().equals(draft.status())) {
            draft = TransferDraft.create();
        }
        if (qr != null) {
            draft.bank(bank(qr.bank()));
            draft.account(qr.account());
            draft.beneficiaryName(null);
            draft.metadata().remove("_options");
            draft.metadata().remove("_option_field");
            draft.metadata().remove("_candidate_choices");
            draft.metadata().put("_origin", "qr");
            source(draft, "bank", "qr");
            source(draft, "account_no", "qr");
            if (qr.amount() != null) {
                draft.amount(qr.amount());
                source(draft, "amount", "qr");
            }
            if (qr.reference() != null) {
                draft.reference(qr.reference());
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
                            CandidateVerifier.verify(
                                    fixtures,
                                    fields.getOrDefault("bank", List.of()),
                                    text,
                                    evidenceOutput,
                                    "bank",
                                    notices),
                    accountField =
                            CandidateVerifier.verify(
                                    fixtures,
                                    fields.getOrDefault("account_no", List.of()),
                                    text,
                                    evidenceOutput,
                                    "account_no",
                                    notices),
                    referenceField =
                            CandidateVerifier.verify(
                                    fixtures,
                                    fields.getOrDefault("reference", List.of()),
                                    text,
                                    evidenceOutput,
                                    "reference",
                                    notices),
                    amountField =
                            CandidateVerifier.verify(
                                    fixtures,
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
                draft.metadata().remove("_clarify_correction");
                if (Objects.toString(output.change_type(), "").equals("correction"))
                    draft.metadata().put("_was_corrected", true);
            }
            for (var entry :
                    Map.of("bank", bankField, "account_no", accountField, "amount", amountField)
                            .entrySet()) {
                if ((qr == null || entry.getKey().equals("amount"))
                        && (entry.getValue().ambiguous() || entry.getValue().value() != null))
                    DraftChoices.update(draft, entry.getKey(), entry.getValue().choices());
            }
            if (amountField.ambiguous()) draft.amount(null);
            if (referenceField.ambiguous()) draft.reference(null);
            if (qr == null) {
                if ((bank != null
                                || account != null
                                || bankField.ambiguous()
                                || accountField.ambiguous())
                        && draft.metadata().get("_option_field") == null)
                    draft.metadata().remove("_options");
                if (bank == null
                        && notices.stream()
                                .anyMatch(n -> "DEMO-UNSUPPORTED-BANK".equals(n.get("tb_code")))) {
                    draft.bank(null);
                    draft.beneficiaryName(null);
                }
                if (bankField.ambiguous()) {
                    draft.bank(null);
                    draft.beneficiaryName(null);
                }
                if (accountField.ambiguous()) {
                    draft.account(null);
                    draft.beneficiaryName(null);
                }
                if (bank != null) {
                    draft.bank(bank(bank));
                    draft.beneficiaryName(null);
                    draft.metadata().put("_origin", "text");
                    source(draft, "bank", origin(fields.getOrDefault("bank", List.of())));
                }
                if (account != null) {
                    draft.account(account);
                    draft.beneficiaryName(null);
                    draft.metadata().put("_origin", "text");
                    source(
                            draft,
                            "account_no",
                            origin(fields.getOrDefault("account_no", List.of())));
                }
            }
            if (reference != null) {
                draft.reference(reference);
                draft.metadata().remove("_ask_reference");
                source(draft, "reference", origin(fields.getOrDefault("reference", List.of())));
            }
            if (amount != null) {
                long value = Long.parseLong(amount);
                if (qr != null && qr.amount() != null && qr.amount() != value) {
                    draft.amount(null);
                    draft.metadata().put("_amount_conflict", true);
                    notices.add(
                            notice(
                                    "AMOUNT_CONFLICT",
                                    "Số tiền trong ảnh và tin nhắn khác nhau. Bạn hãy nhập lại số tiền muốn chuyển."));
                } else {
                    draft.amount(value);
                    draft.metadata().remove("_amount_conflict");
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
                    draft.metadata().put("_origin", "beneficiary");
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
                    draft.metadata().put("_options", options);
                    draft.metadata().remove("_option_field");
                    draft.bank(null);
                    draft.account(null);
                    draft.beneficiaryName(null);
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

    private Result processAction(
            String owner,
            Map<String, Object> input,
            TransferDraft draft,
            List<Map<String, Object>> notices) {
        Map<String, Object> action = Json.map(input.get("action"));
        DraftActions.validateAction(draft == null ? null : draft.view(), action);
        if (ActionType.EDIT_DRAFT.name().equals(action.get("type"))) {
            Map<String, Object> changes = Json.map(action.get("changes"));
            draft.metadata().remove("_clarify_correction");
            if (changes.containsKey("reference")) draft.metadata().remove("_ask_reference");
            if (changes.containsKey("bank_code")) {
                String code = fixtures.bankCode((String) changes.get("bank_code"));
                if (code == null) {
                    throw ApiException.bad(
                            message("error.bank_unsupported", "Ngân hàng không được hỗ trợ"));
                }
                draft.bank(bank(code));
                draft.beneficiaryName(null);
                source(draft, "bank", "selection");
            }
            if (changes.containsKey("account_no")) {
                draft.account((String) changes.get("account_no"));
                draft.beneficiaryName(null);
                source(draft, "account_no", "selection");
            }
            if (changes.containsKey("amount")) {
                draft.amount(((Number) changes.get("amount")).longValue());
                draft.metadata().remove("_amount_conflict");
                source(draft, "amount", "selection");
            }
            if (changes.containsKey("reference")) {
                draft.reference((String) changes.get("reference"));
                source(draft, "reference", "selection");
            }
            if (changes.containsKey("source_account_ref")) {
                var account = fixtures.source(owner, (String) changes.get("source_account_ref"));
                if (account == null) {
                    throw ApiException.bad(
                            message(
                                    "error.source_account_invalid",
                                    "Tài khoản nguồn không hợp lệ"));
                }
                draft.sourceAccount(
                        Map.of("ref", account.get("ref"), "display", account.get("display")));
                source(draft, "source_account", "selection");
            }
            for (String field : List.of("bank", "account_no", "amount"))
                if (changes.containsKey(field.equals("bank") ? "bank_code" : field))
                    DraftChoices.update(draft, field, List.of());
            if (changes.containsKey("bank_code") || changes.containsKey("account_no")) {
                draft.metadata().put("_origin", "text");
                draft.metadata().remove("_options");
                draft.metadata().remove("_option_field");
            }
            draft.metadata().put("_was_corrected", true);
            resolveRecipient(owner, draft, notices);
            return finish(owner, draft, notices);
        }
        String field = (String) draft.metadata().get("_option_field");
        for (Object o : (List<?>) draft.metadata().get("_options")) {
            Map<String, Object> option = Json.map(o);
            if (Objects.equals(action.get("option_ref"), option.get("ref"))) {
                if (field == null) {
                    setRecipient(
                            draft,
                            new Fixtures.Recipient(
                                    (String) option.get("bank"),
                                    (String) option.get("account"),
                                    (String) option.get("name")));
                    draft.metadata().put("_origin", "beneficiary");
                } else {
                    String value = (String) option.get("value");
                    if (field.equals("bank")) {
                        draft.bank(bank(value));
                        draft.beneficiaryName(null);
                    } else if (field.equals("account_no")) {
                        draft.account(value);
                        draft.beneficiaryName(null);
                    } else {
                        draft.amount(Long.parseLong(value));
                        draft.metadata().remove("_amount_conflict");
                    }
                    source(draft, field, "selection");
                    DraftChoices.update(draft, field, List.of());
                }
            }
        }
        draft.metadata().remove("_options");
        draft.metadata().remove("_option_field");
        resolveRecipient(owner, draft, notices);
        return finish(owner, draft, notices);
    }

    Result finish(String owner, TransferDraft draft, List<Map<String, Object>> notices) {
        if (draft != null
                && DraftStatus.RISK.name().equals(DraftPolicy.evaluate(owner, draft, fixtures))) {
            return new Result(
                    null,
                    ChatPhase.CHAT.name(),
                    new ArrayList<>(List.of(ChatCopy.notice("TB-NEW-SAFE", "danger"))),
                    true);
        }
        return renderDraft(draft, notices);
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

    void resolveRecipient(String owner, TransferDraft draft, List<Map<String, Object>> notices) {
        if (draft.bank() != null && draft.account() != null) {
            Fixtures.Recipient recipient = fixtures.lookup(draft.bankCode(), draft.account());
            if (recipient != null) {
                draft.beneficiaryName(recipient.name());
                draft.metadata()
                        .put(
                                "_recipient_in_contacts",
                                fixtures.isSaved(owner, recipient.bank(), recipient.account()));
                if (draft.metadata().get("_option_field") == null)
                    draft.metadata().remove("_options");
            } else draft.beneficiaryName(null);
        }
    }

    static void source(TransferDraft draft, String field, String source) {
        var sources = new LinkedHashMap<>(Json.map(draft.metadata().get("sources")));
        sources.put(field, source);
        draft.metadata().put("sources", sources);
    }

    static String origin(List<Candidate> candidates) {
        return !candidates.isEmpty() ? Objects.toString(candidates.get(0).from(), "text") : "text";
    }

    Map<String, Object> newDraft() {
        return TransferDraft.create().snapshot();
    }

    Map<String, Object> bank(String code) {
        return Map.of("code", code, "name", Objects.toString(fixtures.bankName(code), code));
    }

    void setRecipient(TransferDraft d, Fixtures.Recipient r) {
        d.bank(bank(r.bank()));
        d.account(r.account());
        d.beneficiaryName(r.name());
        source(d, "bank", "beneficiary");
        source(d, "account_no", "beneficiary");
    }

    public static Map<String, Object> notice(String code, String text) {
        return Map.of("type", "notice", "code", code, "content", text);
    }

    private Result renderDraft(TransferDraft d, List<Map<String, Object>> blocks) {
        if (d != null) DraftChoices.prepare(d, fixtures);
        Result result = DraftPresenter.present(d, blocks);
        if (d != null) d.metadata().remove("_was_corrected");
        if (result.draft() != null) result.draft().remove("_was_corrected");
        return result;
    }

    public Result render(Map<String, Object> document, List<Map<String, Object>> blocks) {
        return renderDraft(TransferDraft.wrap(document), blocks);
    }

    void setRecipient(Map<String, Object> document, Fixtures.Recipient recipient) {
        setRecipient(TransferDraft.wrap(document), recipient);
    }
}
