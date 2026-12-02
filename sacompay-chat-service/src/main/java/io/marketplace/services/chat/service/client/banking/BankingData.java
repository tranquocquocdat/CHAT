package io.marketplace.services.chat.service.client.banking;

import io.marketplace.services.chat.model.FundingAccountOption;
import io.marketplace.services.chat.model.banking.Beneficiary;
import io.marketplace.services.chat.model.banking.Recipient;
import io.marketplace.services.chat.model.topup.TopupCatalog;
import io.marketplace.services.chat.model.topup.TopupLimits;
import java.util.List;

/** Business data required by Chat, independent of demo fixtures and upstream JSON. */
public interface BankingData {
    List<FundingAccountOption> sources(String customerId);

    default FundingAccountOption source(String customerId, String ref) {
        return sources(customerId).stream()
                .filter(s -> s.ref().equals(ref))
                .findFirst()
                .orElse(null);
    }

    List<Recipient> matchingRecipients(String customerId, String text);

    List<Beneficiary> beneficiaries(String customerId);

    String bankCode(String value);

    String bankName(String code);

    Recipient lookup(String bank, String account);

    long minimumAmount();

    long perTransferLimit();

    long dailyLimit();

    long dailyUsed(String customerId);

    TopupCatalog topupCatalog();

    TopupLimits topupLimits(String customerId);
}
