package io.marketplace.services.chat.model.api;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** Test-only catalog data; never packaged in the production API. */
@Getter
@AllArgsConstructor
public class DemoBank {
    private final String code;
    private final String providerCode;
    private final String name;
    private final String description;
    private final Boolean supported;
}
