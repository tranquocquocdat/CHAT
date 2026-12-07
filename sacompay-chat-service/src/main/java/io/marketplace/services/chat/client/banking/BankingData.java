package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.client.banking.response.BankInfo;
import io.marketplace.services.chat.client.banking.response.MobileProvider;
import io.marketplace.services.chat.client.banking.response.Recipient;
import io.marketplace.services.chat.client.banking.response.TopupCatalog;
import io.marketplace.services.chat.client.banking.response.TopupLimits;

/**
 * Directory, name inquiry and policy data; account and bene access use their own clients directly.
 */
public interface BankingData {
    /**
     * Receive a normalized, non-null Vietnamese mobile number. Resolve the supported billing
     * operator via the top-up adapter, including number portability when supported. Null means
     * unresolved/unsupported; Chat does not replace it with a local prefix guess.
     */
    default MobileProvider mobileProvider(String phoneNumber) {
        return null;
    }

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
