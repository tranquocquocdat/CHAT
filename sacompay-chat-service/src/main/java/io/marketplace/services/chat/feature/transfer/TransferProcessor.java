package io.marketplace.services.chat.feature.transfer;

import io.marketplace.services.chat.client.ai.mapper.AiResponseMapper;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.banking.BankingData;
import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.feature.transfer.support.BeneficiaryOptions;
import io.marketplace.services.chat.model.ProcessedTurn;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.banking.BankInfo;
import io.marketplace.services.chat.model.banking.FundingAccountOption;
import io.marketplace.services.chat.model.banking.Recipient;
import io.marketplace.services.chat.service.validation.DraftActions;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.*;
import java.util.List;

/** Happy case: verified AI fields -> banking lookup -> form -> plain reply. */
@Component
@RequiredArgsConstructor
public class TransferProcessor {
    private final BankingData banking;
    private final MessageService messages;
    private final DraftActions draftActions;
    private final TransferDraftUpdater draftUpdater;
    private final TransferReplyComposer replies;

    public ProcessedTurn process(
            String customerId,
            MessageRequest input,
            TransferDraftState previous,
            UnderstandResponse ai) {
        List<Recipient> recipients = List.of();
        var accounts = banking.sources(customerId);
        var draft =
                previous == null
                        ? TransferDraftState.builder()
                                .draftId(Json.id())
                                .sourceAccount(
                                        accounts.isEmpty() ? null : accounts.getFirst().summary())
                                .build()
                        : previous.copy();
        draftUpdater.applyAi(draft, input, ai);
        if (draft.bank() == null
                && draft.account() == null
                && AiResponseMapper.recipientUnspecified(ai)) {
            recipients =
                    banking.matchingRecipients(customerId, Objects.toString(input.getText(), ""));
            if (recipients.size() == 1) {
                var recipient = recipients.getFirst();
                draft.bank(bank(recipient.bank())).account(recipient.account());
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
        draftUpdater.applyChanges(draft, changes, accounts);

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
        String reply = policy != null ? policy : replies.question(missing, draft);
        draft.status(
                missing.isEmpty() && policy == null
                        ? DraftStatus.PENDING_CONFIRM.name()
                        : DraftStatus.PENDING_INPUT.name());
        draft.progress().missingFields(missing).lastQuestion(reply);
        return ProcessedTurn.builder().draft(draft).text(reply).build();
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
}
