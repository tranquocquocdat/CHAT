package io.marketplace.services.chat.client.banking.request;

/** Wire contract of the standalone banking test server. */
public record NameInquiryRequest(String bank_code, String account_no) {}
