package io.marketplace.services.chat.service.topup;

import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.mapper.AiIntentMapper;
import io.marketplace.services.chat.mapper.CandidateValues;
import io.marketplace.services.chat.model.FundingAccountOption;
import io.marketplace.services.chat.model.ProcessedTurn;
import io.marketplace.services.chat.model.ai.response.UnderstandResponse;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.topup.MobileTopupDraft;
import io.marketplace.services.chat.model.topup.MobileTopupForm;
import io.marketplace.services.chat.service.client.banking.BankingData;
import io.marketplace.services.chat.service.transfer.DraftActions;
import io.marketplace.services.chat.utils.Json;
import io.marketplace.services.chat.utils.PhoneNumbers;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Happy case: evidenced phone/amount -> catalog/provider/source -> form and reply. */
@Component
@RequiredArgsConstructor
public class MobileTopupProcessor {
    private final BankingData banking;
    private final MessageService messages;
    private final DraftActions draftActions;

    public ProcessedTurn process(
            String customerId,
            MessageRequest input,
            MobileTopupDraft previous,
            UnderstandResponse ai) {
        var accounts = banking.sources(customerId);
        boolean fresh =
                previous == null
                        || (AiContract.RELATION_NEW.equals(ai.relation())
                                && !AiContract.CHANGE_CORRECTION.equals(ai.change_type()));
        var draft =
                fresh
                        ? MobileTopupDraft.builder()
                                .draftId(Json.id())
                                .sourceAccount(
                                        accounts.isEmpty() ? null : accounts.getFirst().summary())
                                .build()
                        : previous.copy();
        {
            var fields = AiIntentMapper.topup(ai);
            if (!fields.phoneNumber().isEmpty())
                draft.phoneNumber(CandidateValues.phone(fields.phoneNumber()));
            if (!fields.amount().isEmpty()) draft.amount(CandidateValues.amount(fields.amount()));
        }
        return resolve(customerId, draft, accounts);
    }

    public ProcessedTurn edit(String customerId, MobileTopupDraft previous, DraftChanges changes) {
        if (previous == null) throw ApiException.stale(messages);
        draftActions.validateChanges(changes, TaskType.TOPUP);
        var accounts = banking.sources(customerId);
        var draft = previous.copy();

        if (changes.getPhoneNumber() != null)
            draft.phoneNumber(PhoneNumbers.normalize(changes.getPhoneNumber()));
        if (changes.getAmount() != null) draft.amount(changes.getAmount());
        if (changes.getSourceAccountRef() != null)
            draft.sourceAccount(
                    accounts.stream()
                            .filter(a -> a.ref().equals(changes.getSourceAccountRef()))
                            .findFirst()
                            .map(a -> a.summary())
                            .orElse(null));

        return resolve(customerId, draft, accounts);
    }

    private ProcessedTurn resolve(
            String customerId, MobileTopupDraft draft, List<FundingAccountOption> accounts) {
        var catalog = banking.topupCatalog();
        draft.amountOptions(catalog.amounts())
                .defaultAmount(
                        catalog.defaultAmount() != null
                                        && catalog.amounts().contains(catalog.defaultAmount())
                                ? catalog.defaultAmount()
                                : null);
        if (draft.amount() != null && !catalog.amounts().contains(draft.amount()))
            draft.amount(null);
        var provider = PhoneNumbers.provider(draft.phoneNumber());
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
        var form = MobileTopupForm.from(draft);
        var missing = form.missingFields();
        String policy = null;
        if (missing.isEmpty()) {
            var limits = banking.topupLimits(customerId);
            if (total > source.balance())
                policy = messages.getMessage("topup.insufficient_balance");
            else if (draft.amount() > limits.perTransaction() || total > limits.remainingDaily())
                policy = messages.getMessage("topup.amount_exceeds_limit");
        }
        String reply = policy != null ? policy : question(missing);
        draft.status(
                missing.isEmpty() && policy == null
                        ? DraftStatus.PENDING_CONFIRM.name()
                        : DraftStatus.PENDING_INPUT.name());
        draft.progress().missingFields(missing).lastQuestion(reply);
        return new ProcessedTurn(draft, reply);
    }

    private String question(List<String> missing) {
        if (missing.size() == 2
                && missing.contains(DraftField.PHONE_NUMBER)
                && missing.contains(DraftField.AMOUNT))
            return messages.getMessage("topup.missing_phone_and_amount");
        if (missing.size() == 1 && missing.contains(DraftField.AMOUNT))
            return messages.getMessage("topup.missing_amount");
        if (missing.contains(DraftField.PHONE_NUMBER))
            return messages.getMessage("topup.ask_phone");
        if (missing.contains(DraftField.PROVIDER_CODE))
            return messages.getMessage("topup.unsupported_provider");
        if (missing.contains(DraftField.AMOUNT)) return messages.getMessage("topup.ask_amount");
        if (missing.contains(DraftField.SOURCE_ACCOUNT))
            return messages.getMessage("topup.ask_source");
        return messages.getMessage("topup.review_draft");
    }
}
