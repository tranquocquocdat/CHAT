package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.client.banking.response.Beneficiary;

import java.util.List;

/** Direct access to saved beneficiaries for the authenticated customer. */
public interface BeneClient {
    List<Beneficiary> beneficiaries(String customerId);
}
