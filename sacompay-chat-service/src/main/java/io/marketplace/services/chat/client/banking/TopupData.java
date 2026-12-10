package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.client.banking.response.MobileProvider;
import io.marketplace.services.chat.client.banking.response.TopupCatalog;
import io.marketplace.services.chat.common.constant.MobileNetwork;
import io.marketplace.services.chat.utils.PhoneNumbers;

import java.util.*;

public final class TopupData {
    private TopupData() {}

    public static final List<Long> AMOUNTS =
            List.of(10000L, 20000L, 30000L, 50000L, 100000L, 200000L, 300000L, 500000L);
    public static final long DEFAULT_AMOUNT = 100000L;
    private static final long FEE = 0L;
    private static final Map<MobileNetwork, List<Long>> NETWORK_AMOUNTS =
            Map.of(
                    MobileNetwork.VIETTEL,
                            List.of(
                                    10000L, 20000L, 30000L, 50000L, 100000L, 200000L, 300000L,
                                    500000L),
                    MobileNetwork.VINAPHONE,
                            List.of(
                                    10000L, 20000L, 30000L, 50000L, 100000L, 200000L, 300000L,
                                    500000L),
                    MobileNetwork.MOBIFONE,
                            List.of(
                                    10000L, 20000L, 30000L, 50000L, 100000L, 200000L, 300000L,
                                    500000L),
                    MobileNetwork.VIETNAMOBILE,
                            List.of(
                                    10000L, 20000L, 30000L, 50000L, 100000L, 200000L, 300000L,
                                    500000L),
                    MobileNetwork.GMOBILE,
                            List.of(
                                    10000L, 20000L, 30000L, 50000L, 100000L, 200000L, 300000L,
                                    500000L));

    public static List<Long> amounts(String providerCode) {
        return providerCode == null ? AMOUNTS : amountsForNetwork(providerCode);
    }

    private static List<Long> amountsForNetwork(String providerCode) {
        MobileNetwork network = MobileNetwork.fromCode(providerCode);
        return network == null ? List.of() : NETWORK_AMOUNTS.get(network);
    }

    public static TopupCatalog catalog() {
        return new TopupCatalog(AMOUNTS, DEFAULT_AMOUNT, FEE);
    }

    private static final Map<String, MobileNetwork> PREFIXES = new HashMap<>();

    static {
        add(MobileNetwork.VIETTEL, "032 033 034 035 036 037 038 039 086 095 096 097 098");
        add(MobileNetwork.VINAPHONE, "081 082 083 084 085 088 091 094");
        add(MobileNetwork.MOBIFONE, "070 076 077 078 079 089 090 093");
        add(MobileNetwork.VIETNAMOBILE, "052 056 058 092");
        add(MobileNetwork.GMOBILE, "059 099");
    }

    private static void add(MobileNetwork network, String prefixes) {
        for (String prefix : prefixes.split(" ")) {
            PREFIXES.put(prefix, network);
        }
    }

    public static MobileProvider provider(String phone) {
        String normalized = PhoneNumbers.normalize(phone);
        MobileNetwork network =
                normalized == null ? null : PREFIXES.get(normalized.substring(0, 3));
        return network == null ? null : new MobileProvider(network.name(), network.displayName());
    }
}
