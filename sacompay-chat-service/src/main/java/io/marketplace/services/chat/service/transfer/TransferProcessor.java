package io.marketplace.services.chat.service.transfer;

import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.mapper.AiIntentMapper;
import io.marketplace.services.chat.mapper.CandidateValues;
import io.marketplace.services.chat.model.BankInfo;
import io.marketplace.services.chat.model.FundingAccountOption;
import io.marketplace.services.chat.model.ProcessedTurn;
import io.marketplace.services.chat.model.ai.response.UnderstandResponse;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.banking.Recipient;
import io.marketplace.services.chat.model.transfer.TransferDraftState;
import io.marketplace.services.chat.model.transfer.TransferForm;
import io.marketplace.services.chat.service.client.banking.BankingData;
import io.marketplace.services.chat.utils.Json;
import java.text.Normalizer;
import java.util.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Happy case: verified AI fields -> banking lookup -> form -> plain reply. */
@Component
@RequiredArgsConstructor
public class TransferProcessor {
    private final BankingData banking;
    private final MessageService messages;
    private final DraftActions draftActions;

    public ProcessedTurn process(
            String customerId,
            MessageRequest input,
            TransferDraftState previous,
            UnderstandResponse ai) {
        List<Recipient> recipients = List.of();
        boolean fresh =
                previous == null
                        || (AiContract.RELATION_NEW.equals(ai.relation())
                                && !AiContract.CHANGE_CORRECTION.equals(ai.change_type()));
        var accounts = banking.sources(customerId);
        var draft =
                fresh
                        ? TransferDraftState.builder()
                                .draftId(Json.id())
                                .sourceAccount(
                                        accounts.isEmpty() ? null : accounts.getFirst().summary())
                                .build()
                        : previous.copy();
        {
            applyAi(draft, input, ai);
            if (draft.bank() == null && draft.account() == null) {
                recipients =
                        banking.matchingRecipients(
                                customerId, Objects.toString(input.getText(), ""));
                if (recipients.size() == 1) {
                    var recipient = recipients.getFirst();
                    draft.bank(bank(recipient.bank())).account(recipient.account());
                }
            }
        }
        return resolve(customerId, draft, accounts, recipients);
    }

    public ProcessedTurn edit(
            String customerId, TransferDraftState previous, DraftChanges changes) {
        if (previous == null) throw ApiException.stale(messages);
        draftActions.validateChanges(changes, TaskType.TRANSFER);
        var accounts = banking.sources(customerId);
        var draft = previous.copy();

        if (changes.getBankCode() != null)
            draft.bank(bank(banking.bankCode(changes.getBankCode())));
        if (changes.getAccountNo() != null) draft.account(changes.getAccountNo());
        if (changes.getAmount() != null) draft.amount(changes.getAmount());
        if (changes.getReference() != null) draft.reference(changes.getReference());
        if (changes.getSourceAccountRef() != null)
            draft.sourceAccount(
                    accounts.stream()
                            .filter(a -> a.ref().equals(changes.getSourceAccountRef()))
                            .findFirst()
                            .map(a -> a.summary())
                            .orElse(null));

        return resolve(customerId, draft, accounts, List.of());
    }

    private ProcessedTurn resolve(
            String customerId,
            TransferDraftState draft,
            List<FundingAccountOption> accounts,
            List<Recipient> recipients) {
        draft.reference(content(draft.reference()));
        draft.beneficiaryOptions(
                BeneficiaryOptions.forDraft(banking, customerId, draft, recipients));
        draft.beneficiaryName(null);
        if (draft.bank() != null && draft.account() != null) {
            var official = banking.lookup(draft.bankCode(), draft.account());
            if (official != null) draft.beneficiaryName(official.name());
        }
        var source =
                draft.sourceAccount() == null
                        ? null
                        : accounts.stream()
                                .filter(a -> a.ref().equals(draft.sourceAccount().ref()))
                                .findFirst()
                                .orElse(null);
        draft.sourceAccount(source == null ? null : source.summary());
        var form = TransferForm.from(draft);
        var missing = form.missingFields();
        String policy = null;
        if (missing.isEmpty()) {
            if (source == null) policy = messages.getMessage("transfer.source_unavailable");
            else if (draft.amount() < banking.minimumAmount())
                policy = messages.getMessage("transfer.amount_below_minimum");
            else if (draft.amount() > banking.perTransferLimit()
                    || draft.amount() > banking.dailyLimit() - banking.dailyUsed(customerId))
                policy = messages.getMessage("transfer.amount_exceeds_limit");
            else if (draft.amount() > source.balance())
                policy = messages.getMessage("transfer.insufficient_balance");
        }
        String reply = policy != null ? policy : question(missing, draft);
        draft.status(
                missing.isEmpty() && policy == null
                        ? DraftStatus.PENDING_CONFIRM.name()
                        : DraftStatus.PENDING_INPUT.name());
        draft.progress().missingFields(missing).lastQuestion(reply);
        return new ProcessedTurn(draft, reply);
    }

    private void applyAi(TransferDraftState draft, MessageRequest input, UnderstandResponse ai) {
        var fields = AiIntentMapper.transfer(ai);
        var image = ai.image();
        var qr =
                input.getImage() != null
                                && image != null
                                && AiContract.IMAGE_OK.equals(image.status())
                                && AiContract.QR_DECODED.equals(image.qrStatus())
                        ? image.qrTransfer()
                        : null;
        if (qr != null) {
            draft.bank(bank(banking.bankCode(qr.bankBin())));
            draft.account(qr.accountNo());
            draft.amount(qr.amount());
            draft.reference(qr.reference());
        } else {
            if (!fields.bank().isEmpty())
                draft.bank(bank(CandidateValues.bank(fields.bank(), banking)));
            if (!fields.accountNo().isEmpty())
                draft.account(CandidateValues.account(fields.accountNo()));
        }
        if ((qr == null || qr.amount() == null) && !fields.amount().isEmpty())
            draft.amount(CandidateValues.amount(fields.amount()));
        if ((qr == null || qr.reference() == null) && !fields.reference().isEmpty())
            draft.reference(CandidateValues.reference(fields.reference()));
    }

    private BankInfo bank(String code) {
        return code == null ? null : new BankInfo(code, banking.bankName(code));
    }

    private String content(String value) {
        String clean =
                Normalizer.normalize(Objects.toString(value, ""), Normalizer.Form.NFD)
                        .replaceAll("\\p{M}", "")
                        .replace('đ', 'd')
                        .replace('Đ', 'D')
                        .replaceAll("[^A-Za-z0-9 .,/_-]", " ")
                        .replaceAll("\\s+", " ")
                        .strip();
        String defaultContent = messages.getMessage("transfer.default_content");
        return clean.isBlank()
                ? defaultContent
                : clean.substring(0, Math.min(clean.length(), ChatProtocol.REFERENCE_LIMIT));
    }

    private String question(List<String> missing, TransferDraftState draft) {
        if (TransferForm.missingAllTransferDetails(missing))
            return messages.getMessage("transfer.missing_all");
        if (missing.contains(DraftField.BANK)) return messages.getMessage("transfer.ask_bank");
        if (missing.contains(DraftField.ACCOUNT_NO))
            return messages.getMessage("transfer.ask_account");
        if (missing.contains(DraftField.BENEFICIARY_NAME))
            return messages.getMessage("transfer.ask_beneficiary_name");
        if (missing.contains(DraftField.AMOUNT))
            return messages.getMessage(
                    "transfer.amount_question",
                    new Object[] {draft.account(), draft.bank().name()});
        if (missing.contains(DraftField.SOURCE_ACCOUNT))
            return messages.getMessage("transfer.ask_source");
        return messages.getMessage("transfer.review_draft");
    }
}
