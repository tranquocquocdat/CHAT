package io.marketplace.services.chat.common.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum MobileNetwork {
    VIETTEL("Viettel"),
    VINAPHONE("VinaPhone"),
    MOBIFONE("MobiFone"),
    VIETNAMOBILE("Vietnamobile"),
    GMOBILE("Gmobile");

    private final String displayName;

    public static MobileNetwork fromCode(String code) {
        for (MobileNetwork network : values()) {
            if (network.name().equals(code)) {
                return network;
            }
        }
        return null;
    }
}
