package io.marketplace.services.chat.model.banking;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BankInfo(String code, String name) {}
