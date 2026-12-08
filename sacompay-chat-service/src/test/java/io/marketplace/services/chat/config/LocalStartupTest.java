package io.marketplace.services.chat.config;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.marketplace.services.chat.client.transaction.TransactionResultClient;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.ErrorCode;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:local-startup;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
            "chat.ai.azure.base-url=http://127.0.0.1:1",
            "chat.ai.azure.key=test-only-key"
        })
@AutoConfigureMockMvc
@ActiveProfiles({"local", "debug", "h2"})
class LocalStartupTest {
    @Autowired MockMvc mvc;
    @Autowired TransactionResultClient transactionResultClient;

    @Test
    void localDebugStartsAndOpensSessionWithoutOracleOrToken() throws Exception {
        mvc.perform(post("/sami/v1/chats"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.chatId").isNotEmpty());
    }

    @Test
    void debugAdapterDoesNotInventSuccessfulTransactionResults() {
        assertThatThrownBy(() -> transactionResultClient.lookup(TaskType.TRANSFER, "unknown"))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        error ->
                                assertThat(error.code)
                                        .isEqualTo(ErrorCode.RESULT_LOOKUP_UNAVAILABLE));
    }
}
