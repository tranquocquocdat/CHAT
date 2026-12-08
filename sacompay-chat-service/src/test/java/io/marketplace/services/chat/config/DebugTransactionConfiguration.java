package io.marketplace.services.chat.config;

import io.marketplace.services.chat.client.transaction.TransactionResultClient;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.common.exception.LocalizedApiException;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("debug")
public class DebugTransactionConfiguration {
    @Bean
    @ConditionalOnMissingBean(TransactionResultClient.class)
    TransactionResultClient debugTransactionResultClient() {
        return (taskType, transactionId) -> {
            throw new LocalizedApiException(
                    ErrorCode.SERVICE_UNAVAILABLE,
                    ErrorCode.RESULT_LOOKUP_UNAVAILABLE,
                    "transaction.lookup_unavailable",
                    true);
        };
    }
}
