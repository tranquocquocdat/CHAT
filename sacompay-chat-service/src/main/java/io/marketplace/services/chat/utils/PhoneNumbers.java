package io.marketplace.services.chat.utils;

/** Normalizes phone input; provider lookup belongs to the business service. */
public final class PhoneNumbers {
    private PhoneNumbers() {}

    public static String normalize(String value) {
        if (value == null) return null;
        String phone = value.strip().replaceAll("[\\s().-]", "");
        if (phone.startsWith("+84")) phone = "0" + phone.substring(3);
        else if (phone.startsWith("84")) phone = "0" + phone.substring(2);
        return phone.matches("0[35789][0-9]{8}") ? phone : null;
    }
}
