package vn.sacompay.chat.transfer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** A persisted selection ref, with either a verified value or recipient destination. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DraftOption(
        String ref,
        String label,
        String detail,
        String value,
        String bank,
        String account,
        String name) {}
