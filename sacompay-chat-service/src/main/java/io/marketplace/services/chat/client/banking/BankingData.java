package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.client.banking.response.BankInfo;
import io.marketplace.services.chat.client.banking.response.MobileProvider;
import io.marketplace.services.chat.client.banking.response.Recipient;
import io.marketplace.services.chat.client.banking.response.TopupCatalog;
import io.marketplace.services.chat.client.banking.response.TopupLimits;

public interface BankingData {

    default MobileProvider mobileProvider(String phoneNumber) {
        return null;
    }

    String bankCode(String value);

    String bankName(String code);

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
