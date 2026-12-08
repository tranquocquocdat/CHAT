package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.client.banking.response.FundingAccountOption;

import java.util.List;

public interface BankInfoClient {
    List<FundingAccountOption> accounts(String customerId);
}
