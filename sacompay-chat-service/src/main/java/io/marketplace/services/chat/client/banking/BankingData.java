package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.client.banking.response.BankInfo;
import io.marketplace.services.chat.client.banking.response.MobileProvider;
import io.marketplace.services.chat.client.banking.response.Recipient;
import io.marketplace.services.chat.client.banking.response.TopupCatalog;
import io.marketplace.services.chat.client.banking.response.TopupLimits;

import java.util.List;

public interface BankingData {

    default MobileProvider mobileProvider(String phoneNumber) {
        return TopupData.provider(phoneNumber);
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

    default TopupCatalog topupCatalog() {
        return TopupData.catalog();
    }

    default TopupCatalog topupCatalog(String providerCode) {
        TopupCatalog catalog = topupCatalog();
        List<Long> amounts =
                TopupData.amounts(providerCode).stream()
                        .filter(catalog.amounts()::contains)
                        .toList();
        Long defaultAmount =
                catalog.defaultAmount() != null && amounts.contains(catalog.defaultAmount())
                        ? catalog.defaultAmount()
                        : null;
        return new TopupCatalog(amounts, defaultAmount, catalog.fee());
    }

    TopupLimits topupLimits(String customerId);
}
