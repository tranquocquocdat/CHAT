package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.model.banking.Beneficiary;

import java.util.List;

/** SacomPay adapter supplies the authenticated customer's saved beneficiaries. */
public interface BeneClient {
    List<Beneficiary> beneficiaries(String customerId);
}
