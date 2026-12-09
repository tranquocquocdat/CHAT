package io.marketplace.services.chat.feature.transfer;

import io.marketplace.services.chat.client.ai.mapper.AiResponseMapper;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.banking.BankInfoClient;
import io.marketplace.services.chat.client.banking.BankingData;
import io.marketplace.services.chat.client.banking.BeneClient;
import io.marketplace.services.chat.client.banking.response.BankInfo;
import io.marketplace.services.chat.client.banking.response.Beneficiary;
import io.marketplace.services.chat.client.banking.response.FundingAccountOption;
import io.marketplace.services.chat.client.banking.response.Recipient;
import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.feature.transfer.support.BeneficiaryOptions;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.service.validation.DraftActions;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.*;
import java.util.List;

@Component
@RequiredArgsConstructor
public class TransferProcessor {
    private final BankingData banking;
    private final BankInfoClient bankInfoClient;
    private final BeneClient beneClient;
    private final MessageService messageService;
    private final DraftActions draftActions;
    private final TransferDraftUpdater transferDraftUpdater;
    private final TransferReplyComposer transferReplyComposer;

    public ProcessedTurn process(
            String customerId,
            MessageRequest input,
            TransferDraftState previous,
            UnderstandResponse ai) {
        List<FundingAccountOption> accounts = bankInfoClient.accounts(customerId);
        TransferDraftState draft =
                previous == null
                        ? TransferDraftState.builder()
                                .draftId(Json.id())
                                .sourceAccount(
                                        accounts.isEmpty() ? null : accounts.getFirst().summary())
                                .build()
                        : previous.copy();
        transferDraftUpdater.applyAi(draft, input, ai);
        String recipientText =
                draft.bank() == null
                                && draft.account() == null
                                && AiResponseMapper.recipientUnspecified(ai)
                        ? Objects.toString(input.getText(), "")
                        : null;
        return resolve(customerId, draft, accounts, recipientText);
    }

    public ProcessedTurn edit(
            String customerId, TransferDraftState previous, DraftChanges changes) {
        if (previous == null) {
            throw ApiException.stale(messageService);
        }
        draftActions.validateChanges(changes, TaskType.TRANSFER);
        List<FundingAccountOption> accounts = bankInfoClient.accounts(customerId);
        TransferDraftState draft = previous.copy();
        transferDraftUpdater.applyChanges(draft, changes, accounts);

        return resolve(customerId, draft, accounts, null);
    }

    private ProcessedTurn resolve(
            String customerId,
            TransferDraftState draft,
            List<FundingAccountOption> accounts,
            String recipientText) {
        draft.reference(content(draft.reference()));

        List<Beneficiary> saved =
                recipientText != null || BeneficiaryOptions.needsOptions(draft)
                        ? List.copyOf(beneClient.beneficiaries(customerId))
                        : List.of();
        List<Recipient> recipients =
                recipientText == null
                        ? List.of()
                        : BeneficiaryOptions.matchingRecipients(saved, recipientText);
        if (recipients.size() == 1) {
            Recipient recipient = recipients.getFirst();
            draft.bank(bank(recipient.bank())).account(recipient.account());
        }
        draft.beneficiaryOptions(BeneficiaryOptions.forDraft(banking, saved, draft, recipients));
        draft.beneficiaryName(null);
        if (draft.bank() != null && draft.account() != null) {
            Recipient official = banking.lookup(draft.bankCode(), draft.account());
            if (official != null) {
                draft.beneficiaryName(official.name());
            }
        }
        FundingAccountOption source =
                draft.sourceAccount() == null
                        ? null
                        : accounts.stream()
                                .filter(a -> a.ref().equals(draft.sourceAccount().ref()))
                                .findFirst()
                                .orElse(null);
        draft.sourceAccount(source == null ? null : source.summary());
        List<String> missing = draft.missingFields();
        String policy = null;
        if (missing.isEmpty()) {
            if (source == null) {
                policy = messageService.getMessage("transfer.source_unavailable");
            } else if (draft.amount() < banking.minimumAmount()) {
                policy = messageService.getMessage("transfer.amount_below_minimum");
            } else if (draft.amount() > banking.perTransferLimit()
                    || draft.amount() > banking.dailyLimit() - banking.dailyUsed(customerId)) {
                policy = messageService.getMessage("transfer.amount_exceeds_limit");
            } else if (draft.amount() > source.balance()) {
                policy = messageService.getMessage("transfer.insufficient_balance");
            }
        }
        String reply = policy != null ? policy : transferReplyComposer.question(missing, draft);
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
        String defaultContent = messageService.getMessage("transfer.default_content");
        return clean.isBlank()
                ? defaultContent
                : clean.substring(0, Math.min(clean.length(), ChatProtocol.REFERENCE_LIMIT));
    }
}
