package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.feature.topup.support.TopupCatalog;
import io.marketplace.services.chat.feature.topup.support.TopupLimits;
import io.marketplace.services.chat.model.banking.BankInfo;
import io.marketplace.services.chat.model.banking.Beneficiary;
import io.marketplace.services.chat.model.banking.FundingAccountOption;
import io.marketplace.services.chat.model.banking.MobileProvider;
import io.marketplace.services.chat.model.banking.Recipient;

import java.util.List;

/** Business data required by Chat, independent of demo fixtures and upstream JSON. */
public interface BankingData {
    /**
     * Receive a normalized, non-null Vietnamese mobile number. Resolve the supported billing
     * operator via the top-up adapter, including number portability when supported. Null means
     * unresolved/unsupported; Chat does not replace it with a local prefix guess.
     */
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
