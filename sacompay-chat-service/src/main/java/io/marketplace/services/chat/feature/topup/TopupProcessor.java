package io.marketplace.services.chat.feature.topup;

import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.banking.BankInfoClient;
import io.marketplace.services.chat.client.banking.BankingData;
import io.marketplace.services.chat.client.banking.response.FundingAccountOption;
import io.marketplace.services.chat.client.banking.response.MobileProvider;
import io.marketplace.services.chat.client.banking.response.TopupCatalog;
import io.marketplace.services.chat.client.banking.response.TopupLimits;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.service.validation.DraftActions;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.*;
import java.util.List;

@Component
@RequiredArgsConstructor
public class TopupProcessor {
    private final BankingData banking;
    private final BankInfoClient bankInfoClient;
    private final MessageService messageService;
    private final DraftActions draftActions;
    private final TopupDraftUpdater topupDraftUpdater;
    private final TopupReplyComposer topupReplyComposer;

    public ProcessedTurn process(
            String customerId,
            MessageRequest input,
            TopupDraftState previous,
            UnderstandResponse ai) {
        List<FundingAccountOption> accounts = bankInfoClient.accounts(customerId);
        TopupDraftState draft =
                previous == null
                        ? TopupDraftState.builder()
                                .draftId(Json.id())
                                .sourceAccount(
                                        accounts.isEmpty() ? null : accounts.getFirst().summary())
                                .build()
                        : previous.copy();
        topupDraftUpdater.applyAi(draft, input, ai);
        return resolve(customerId, draft, accounts);
    }

    public ProcessedTurn edit(String customerId, TopupDraftState previous, DraftChanges changes) {
        if (previous == null) {
            throw ApiException.stale(messageService);
        }
        draftActions.validateChanges(changes, TaskType.TOPUP);
        List<FundingAccountOption> accounts = bankInfoClient.accounts(customerId);
        TopupDraftState draft = previous.copy();
        topupDraftUpdater.applyChanges(draft, changes, accounts);

        return resolve(customerId, draft, accounts);
    }

    private ProcessedTurn resolve(
            String customerId, TopupDraftState draft, List<FundingAccountOption> accounts) {

        MobileProvider provider =
                draft.phoneNumber() == null ? null : banking.mobileProvider(draft.phoneNumber());
        TopupCatalog catalog = banking.topupCatalog(provider == null ? null : provider.code());
        draft.amountOptions(catalog.amounts())
                .defaultAmount(
                        catalog.defaultAmount() != null
                                        && catalog.amounts().contains(catalog.defaultAmount())
                                ? catalog.defaultAmount()
                                : null);
        if (draft.amount() != null && !catalog.amounts().contains(draft.amount())) {
            draft.amount(null);
        }
        FundingAccountOption source =
                draft.sourceAccount() == null
                        ? null
                        : accounts.stream()
                                .filter(a -> a.ref().equals(draft.sourceAccount().ref()))
                                .findFirst()
                                .orElse(null);
        Long total = draft.amount() == null ? null : Math.addExact(draft.amount(), catalog.fee());
        draft.providerCode(provider == null ? null : provider.code())
                .providerName(provider == null ? null : provider.name())
                .fee(catalog.fee())
                .totalAmount(total)
                .sourceAccount(source == null ? null : source.summary());
        List<String> missing = draft.missingFields();
        String policy = null;
        if (missing.isEmpty()) {
            TopupLimits limits = banking.topupLimits(customerId);
            if (total > source.balance()) {
                policy = messageService.getMessage("topup.insufficient_balance");
            } else if (draft.amount() > limits.perTransaction()
                    || total > limits.remainingDaily()) {
                policy = messageService.getMessage("topup.amount_exceeds_limit");
            }
        }
        String reply = policy != null ? policy : topupReplyComposer.question(missing);
        draft.status(
                missing.isEmpty() && policy == null
                        ? DraftStatus.PENDING_CONFIRM.name()
                        : DraftStatus.PENDING_INPUT.name());
        draft.progress().missingFields(missing).lastQuestion(reply);
        return ProcessedTurn.builder().draft(draft).text(reply).build();
    }
}
