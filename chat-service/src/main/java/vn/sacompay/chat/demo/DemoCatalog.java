package vn.sacompay.chat.demo;

import java.util.List;

/** Display-only fixture data; these IDs are not draft selection refs. */
public record DemoCatalog(
        String dataset,
        List<Bank> banks,
        List<Beneficiary> beneficiaries,
        List<SourceAccount> accounts) {
    public record SourceAccount(String ref, String display, long balance) {}

    public record Bank(
            String code,
            String provider_code,
            String name,
            String description,
            boolean supported) {}

    public record Beneficiary(
            String id,
            String display_name,
            String name,
            String bank_code,
            String bank_name,
            String account_no) {}
}
