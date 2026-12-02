package io.marketplace.services.chat.utils;

import java.util.*;

/** Phone normalization and provider-prefix fixtures for this read-only demo. */
public final class PhoneNumbers {
    private PhoneNumbers() {}

    public record Provider(String code, String name) {}

    private static final Map<String, Provider> PREFIXES = new HashMap<>();

    static {
        add("VIETTEL", "Viettel", "032 033 034 035 036 037 038 039 086 096 097 098");
        add("VINAPHONE", "VinaPhone", "081 082 083 084 085 088 091 094");
        add("MOBIFONE", "MobiFone", "070 076 077 078 079 089 090 093");
        add("VIETNAMOBILE", "Vietnamobile", "056 058 092");
        add("GMOBILE", "Gmobile", "059 099");
    }

    private static void add(String code, String name, String prefixes) {
        for (String prefix : prefixes.split(" ")) PREFIXES.put(prefix, new Provider(code, name));
    }

    public static String normalize(String value) {
        if (value == null) return null;
        String phone = value.strip().replaceAll("[\\s().-]", "");
        if (phone.startsWith("+84")) phone = "0" + phone.substring(3);
        else if (phone.startsWith("84")) phone = "0" + phone.substring(2);
        return phone.matches("0[35789][0-9]{8}") ? phone : null;
    }

    public static Provider provider(String phone) {
        return phone == null || phone.length() < 3 ? null : PREFIXES.get(phone.substring(0, 3));
    }
}
