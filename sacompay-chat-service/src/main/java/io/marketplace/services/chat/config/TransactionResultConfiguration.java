package io.marketplace.services.chat.config;

import io.marketplace.services.chat.common.constant.ErrorCode;

import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.service.client.transaction.TransactionResultClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.*;

@Configuration
public class TransactionResultConfiguration {
    @Bean
    @ConditionalOnMissingBean(TransactionResultClient.class)
    TransactionResultClient unavailableResultLookup() {
        return (task, id) -> {
            throw new ApiException(
                    503,
                    ErrorCode.RESULT_LOOKUP_UNAVAILABLE,
                    "Transaction result lookup is not configured.",
                    true);
        };
    }
}
