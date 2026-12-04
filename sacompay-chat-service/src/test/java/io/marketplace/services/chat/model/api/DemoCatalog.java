package io.marketplace.services.chat.model.api;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** Test-only catalog data; never packaged in the production API. */
@Getter
@AllArgsConstructor
public class DemoCatalog {
    private final String dataset;
    private final java.util.List<DemoBank> banks;
    private final java.util.List<DemoBeneficiary> beneficiaries;
    private final java.util.List<SourceAccountOption> accounts;
}
