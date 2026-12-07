package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.client.banking.response.FundingAccountOption;

import java.util.List;

/**
 * Direct account access. Core integration supplies typed results; mock implementations live in
 * tests.
 */
public interface BankInfoClient {
    List<FundingAccountOption> accounts(String customerId);
}
