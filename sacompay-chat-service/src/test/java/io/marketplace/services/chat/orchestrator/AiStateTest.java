package io.marketplace.services.chat.orchestrator;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.common.constant.AiChangeType;
import io.marketplace.services.chat.common.constant.AiImageStatus;
import io.marketplace.services.chat.common.constant.AiRelation;

import org.junit.jupiter.api.Test;

import java.util.Locale;

class AiStateTest {
    @Test
    void mapsEveryContractValueToItsEnumWithoutAcceptingUnknownValues() {
        for (AiRelation value : AiRelation.values()) {
            assertThat(AiRelation.fromValue(value.name().toLowerCase(Locale.ROOT))).isSameAs(value);
        }
        for (AiChangeType value : AiChangeType.values()) {
            assertThat(AiChangeType.fromValue(value.name().toLowerCase(Locale.ROOT)))
                    .isSameAs(value);
        }
        for (AiImageStatus value : AiImageStatus.values()) {
            assertThat(AiImageStatus.fromValue(value.name())).isSameAs(value);
        }
        assertThat(AiRelation.fromValue(null)).isNull();
        assertThat(AiChangeType.fromValue(null)).isNull();
        assertThat(AiImageStatus.fromValue("")).isNull();
        assertThatIllegalArgumentException().isThrownBy(() -> AiRelation.fromValue("NEW"));
        assertThatIllegalArgumentException().isThrownBy(() -> AiChangeType.fromValue("unknown"));
        assertThat(AiImageStatus.fromValue("unknown")).isNull();
    }
}
