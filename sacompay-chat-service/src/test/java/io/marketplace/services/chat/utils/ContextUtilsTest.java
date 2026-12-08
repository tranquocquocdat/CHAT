package io.marketplace.services.chat.utils;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.common.context.RequestContext;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ContextUtilsTest {
    @AfterEach
    void clearContext() {
        ContextUtils.clear();
    }

    @Test
    void standaloneUsesMockIdentityWithoutToken() {
        ContextUtils.clear();
        assertThat(ContextUtils.customerId()).isEqualTo("demo-alice");
        assertThat(ContextUtils.userName()).isEqualTo("0901234567");
    }

    @Test
    void commonContextTakesPrecedenceOverMockIdentity() {
        ContextUtils.set(
                RequestContext.builder()
                        .customerId("customer-from-common")
                        .userName("0971234567")
                        .build());
        assertThat(ContextUtils.customerId()).isEqualTo("customer-from-common");
        assertThat(ContextUtils.userName()).isEqualTo("0971234567");
    }
}
