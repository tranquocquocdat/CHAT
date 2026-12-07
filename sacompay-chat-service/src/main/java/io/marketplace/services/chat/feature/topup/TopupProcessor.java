package io.marketplace.services.chat.feature.topup;

import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.banking.BankInfoClient;
import io.marketplace.services.chat.client.banking.BankingData;
import io.marketplace.services.chat.client.banking.response.FundingAccountOption;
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

/** Happy case: evidenced phone/amount -> catalog/provider/source -> form and reply. */
@Component
@RequiredArgsConstructor
public class TopupProcessor {
    private final BankingData banking;
    private final BankInfoClient accountClient;
    private final MessageService messages;
    private final DraftActions draftActions;
    private final TopupDraftUpdater draftUpdater;
    private final TopupReplyComposer replies;

    public ProcessedTurn process(
            String customerId,
            MessageRequest input,
            TopupDraftState previous,
            UnderstandResponse ai) {
        var accounts = accountClient.accounts(customerId);
        var draft =
                previous == null
                        ? TopupDraftState.builder()
                                .draftId(Json.id())
                                .sourceAccount(
                                        accounts.isEmpty() ? null : accounts.getFirst().summary())
                                .build()
                        : previous.copy();
        draftUpdater.applyAi(draft, input, ai);
        return resolve(customerId, draft, accounts);
    }

    public ProcessedTurn edit(String customerId, TopupDraftState previous, DraftChanges changes) {
        if (previous == null) throw ApiException.stale(messages);
        draftActions.validateChanges(changes, TaskType.TOPUP);
        var accounts = accountClient.accounts(customerId);
        var draft = previous.copy();
        draftUpdater.applyChanges(draft, changes, accounts);

        return resolve(customerId, draft, accounts);
    }

    private ProcessedTurn resolve(
            String customerId, TopupDraftState draft, List<FundingAccountOption> accounts) {
        // Independent reads once the phone is known; mutate the draft after both return.
        var catalog = banking.topupCatalog();
        var provider =
                draft.phoneNumber() == null ? null : banking.mobileProvider(draft.phoneNumber());
        draft.amountOptions(catalog.amounts())
                .defaultAmount(
                        catalog.defaultAmount() != null
                                        && catalog.amounts().contains(catalog.defaultAmount())
                                ? catalog.defaultAmount()
                                : null);
        if (draft.amount() != null && !catalog.amounts().contains(draft.amount()))
            draft.amount(null);
        var source =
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
        var missing = draft.missingFields();
        String policy = null;
        if (missing.isEmpty()) {
            var limits = banking.topupLimits(customerId);
            if (total > source.balance())
                policy = messages.getMessage("topup.insufficient_balance");
            else if (draft.amount() > limits.perTransaction() || total > limits.remainingDaily())
                policy = messages.getMessage("topup.amount_exceeds_limit");
        }
        String reply = policy != null ? policy : replies.question(missing);
        draft.status(
                missing.isEmpty() && policy == null
                        ? DraftStatus.PENDING_CONFIRM.name()
                        : DraftStatus.PENDING_INPUT.name());
        draft.progress().missingFields(missing).lastQuestion(reply);
        return ProcessedTurn.builder().draft(draft).text(reply).build();
    }
}
