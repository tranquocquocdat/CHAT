package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.model.banking.FundingAccountOption;

import java.util.List;

/** SacomPay adapter supplies source accounts; no mock transport is packaged here. */
public interface BankInfoClient {
    List<FundingAccountOption> accounts(String customerId);
}
