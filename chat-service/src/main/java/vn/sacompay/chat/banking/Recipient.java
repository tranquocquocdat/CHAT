package vn.sacompay.chat.banking;

/** Account identity; a saved name is not an official name-inquiry result. */
public record Recipient(String bank, String account, String name) {}
