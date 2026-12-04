package io.marketplace.services.chat.model.api;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** Test-only catalog data; never packaged in the production API. */
@Getter
@AllArgsConstructor
public class DemoBeneficiary {
    private final String id;
    private final String displayName;
    private final String name;
    private final String bankCode;
    private final String bankName;
    private final String accountNo;
}
