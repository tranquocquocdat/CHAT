package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.feature.topup.model.TopupCatalog;
import io.marketplace.services.chat.feature.topup.model.TopupLimits;
import io.marketplace.services.chat.model.BankInfo;
import io.marketplace.services.chat.model.FundingAccountOption;
import io.marketplace.services.chat.model.banking.Beneficiary;
import io.marketplace.services.chat.model.banking.MobileProvider;
import io.marketplace.services.chat.model.banking.Recipient;

import java.util.List;

/** Business data required by Chat, independent of demo fixtures and upstream JSON. */
public interface BankingData {
    /** Resolve via the top-up business adapter, including number portability when supported. */
    default MobileProvider mobileProvider(String phoneNumber) {
        return null;
    }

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

    /**
     * Resolve an exact NAPAS bank code through SacomPay's bankNapasCode directory. The returned
     * BankInfo uses the provider bankCode required by Name Inquiry. Unavailable, unsupported or
     * unknown entries must return null; never infer aliases.
     */
    default BankInfo bankByNapasCode(String napasCode) {
        return null;
    }

    Recipient lookup(String bank, String account);

    long minimumAmount();

    long perTransferLimit();

    long dailyLimit();

    long dailyUsed(String customerId);

    TopupCatalog topupCatalog();

    TopupLimits topupLimits(String customerId);
}
