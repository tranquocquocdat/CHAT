package vn.sacompay.chat.transaction;

import org.springframework.context.annotation.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import vn.sacompay.chat.support.ApiException;

@Configuration
public class TransactionResultConfiguration {
    @Bean
    @ConditionalOnMissingBean(TransactionResultClient.class)
    TransactionResultClient unavailableResultLookup() {
        return (task, id) -> {
            throw new ApiException(
                    503,
                    "RESULT_LOOKUP_UNAVAILABLE",
                    "Transaction result lookup is not configured.",
                    true);
        };
    }
}
