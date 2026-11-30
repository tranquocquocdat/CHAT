package vn.sacompay.chat.demo;

import vn.sacompay.chat.model.SourceAccountOption;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Display-only fixture data; these IDs are not draft selection refs. */
public record DemoCatalog(
        String dataset,
        List<Bank> banks,
        List<Beneficiary> beneficiaries,
        List<SourceAccountOption> accounts) {
    public record Bank(
            String code,
            @JsonProperty("providerCode") String provider_code,
            String name,
            String description,
            boolean supported) {}

    public record Beneficiary(
            String id,
            @JsonProperty("displayName") String display_name,
            String name,
            @JsonProperty("bankCode") String bank_code,
            @JsonProperty("bankName") String bank_name,
            @JsonProperty("accountNo") String account_no) {}
}
