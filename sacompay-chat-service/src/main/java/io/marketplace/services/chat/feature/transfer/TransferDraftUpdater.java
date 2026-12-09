package io.marketplace.services.chat.feature.transfer;

import io.marketplace.services.chat.client.ai.mapper.AiResponseMapper;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.ai.response.component.AiResponseBankResolution;
import io.marketplace.services.chat.client.ai.response.component.AiResponseQrTransfer;
import io.marketplace.services.chat.client.banking.BankingData;
import io.marketplace.services.chat.client.banking.response.BankInfo;
import io.marketplace.services.chat.client.banking.response.FundingAccountOption;
import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.MessageRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

@Component
@RequiredArgsConstructor
public class TransferDraftUpdater {
    private final BankingData banking;

    public void applyAi(TransferDraftState draft, MessageRequest input, UnderstandResponse ai) {
        TransferAiFields fields = AiResponseMapper.transfer(ai);
        AiResponseQrTransfer qr = AiResponseMapper.qr(ai, input);
        if (qr != null) {
            draft.account(qr.accountNo());
            draft.amount(qr.amount());
            draft.reference(qr.reference());
        } else {
            if (!fields.accountNo().isEmpty()) {
                draft.account(AiResponseMapper.account(fields.accountNo()));
            }
        }
        List<AiResponseBankResolution> resolutions = AiResponseMapper.bankResolutions(ai);
        if (resolutions.size() > 1) {

            draft.bank(null).account(null);
        } else if (resolutions.size() == 1 && !AiResponseMapper.recipientUnspecified(ai)) {
            AiResponseBankResolution resolution = resolutions.getFirst();
            draft.bank(
                    AiContract.BANK_RESOLVED.equals(resolution.status())
                                    && resolution.bankCode() != null
                                    && Objects.equals(resolution.account_no(), draft.account())
                            ? banking.bankByNapasCode(resolution.bankCode())
                            : null);
        } else if (qr != null || !fields.bank().isEmpty()) {

            draft.bank(null);
        }
        if ((qr == null || qr.amount() == null) && !fields.amount().isEmpty()) {
            draft.amount(AiResponseMapper.amount(fields.amount()));
        }
        if ((qr == null || qr.reference() == null) && !fields.reference().isEmpty()) {
            draft.reference(AiResponseMapper.reference(fields.reference()));
        }
    }

    public void applyChanges(
            TransferDraftState draft, DraftChanges changes, List<FundingAccountOption> accounts) {
        if (changes.getBankCode() != null) {
            String code = banking.bankCode(changes.getBankCode());
            draft.bank(code == null ? null : new BankInfo(code, banking.bankName(code)));
        }
        if (changes.getAccountNo() != null) {
            draft.account(changes.getAccountNo());
        }
        if (changes.getAmount() != null) {
            draft.amount(changes.getAmount());
        }
        if (changes.getReference() != null) {
            draft.reference(changes.getReference());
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
