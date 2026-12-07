package io.marketplace.services.chat.client.banking.response;

/** Account identity; a saved name is not an official name-inquiry result. */
public record Recipient(String bank, String account, String name) {}
