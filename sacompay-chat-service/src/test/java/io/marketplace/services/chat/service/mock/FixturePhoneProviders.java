package io.marketplace.services.chat.service.mock;

import io.marketplace.services.chat.model.banking.MobileProvider;

import java.util.*;

/** Prefix catalog used only by tests; production resolves the actual operator externally. */
public final class FixturePhoneProviders {
    private FixturePhoneProviders() {}

    private static final Map<String, MobileProvider> PREFIXES = new HashMap<>();

    static {
        add("VIETTEL", "Viettel", "032 033 034 035 036 037 038 039 086 096 097 098");
        add("VINAPHONE", "VinaPhone", "081 082 083 084 085 088 091 094");
        add("MOBIFONE", "MobiFone", "070 076 077 078 079 089 090 093");
        add("VIETNAMOBILE", "Vietnamobile", "056 058 092");
        add("GMOBILE", "Gmobile", "059 099");
    }

    private static void add(String code, String name, String prefixes) {
        for (String prefix : prefixes.split(" "))
            PREFIXES.put(prefix, new MobileProvider(code, name));
    }

    public static MobileProvider provider(String phone) {
        return phone == null || phone.length() < 3 ? null : PREFIXES.get(phone.substring(0, 3));
    }
}
