package io.marketplace.services.chat.feature.topup;

import io.marketplace.services.chat.client.ai.mapper.AiResponseMapper;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.banking.response.FundingAccountOption;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.utils.PhoneNumbers;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class TopupDraftUpdater {
    public void applyAi(TopupDraftState draft, MessageRequest input, UnderstandResponse ai) {
        TopupAiFields fields = AiResponseMapper.topup(ai);
        if (!fields.phoneNumber().isEmpty()) {
            draft.phoneNumber(AiResponseMapper.phone(fields.phoneNumber()));
        }
        if (!fields.amount().isEmpty()) {
            draft.amount(AiResponseMapper.amount(fields.amount()));
        }
    }

    public void applyChanges(
            TopupDraftState draft, DraftChanges changes, List<FundingAccountOption> accounts) {
        if (changes.getPhoneNumber() != null) {
            draft.phoneNumber(PhoneNumbers.normalize(changes.getPhoneNumber()));
        }
        if (changes.getAmount() != null) {
            draft.amount(changes.getAmount());
        }
        if (changes.getSourceAccountRef() != null) {
            draft.sourceAccount(
                    accounts.stream()
                            .filter(a -> a.ref().equals(changes.getSourceAccountRef()))
                            .findFirst()
                            .map(FundingAccountOption::summary)
                            .orElse(null));
        }
    }
}
