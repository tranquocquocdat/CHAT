package io.marketplace.services.chat.model.api;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** Test-only catalog data; never packaged in the production API. */
@Getter
@AllArgsConstructor
public class SourceAccountOption {
    private final String ref;
    private final String display;
    private final Long balance;
}
