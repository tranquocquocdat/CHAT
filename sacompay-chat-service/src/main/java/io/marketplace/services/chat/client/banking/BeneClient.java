package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.client.banking.response.Beneficiary;

import java.util.List;

public interface BeneClient {
    List<Beneficiary> beneficiaries(String customerId);
}
