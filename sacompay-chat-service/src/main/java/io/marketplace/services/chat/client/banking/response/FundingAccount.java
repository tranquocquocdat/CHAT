package io.marketplace.services.chat.client.banking.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FundingAccount(String ref, String display) {}
