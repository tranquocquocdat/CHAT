package io.marketplace.services.chat.repository;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.client.transaction.TransactionResultClient;
import io.marketplace.services.chat.model.api.OpenChatResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:fresh-jpa;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
            "spring.liquibase.change-log=classpath:db/liquibase/changelog/oracle/liquibase-changelog.xml"
        })
@ActiveProfiles({"local", "h2"})
class FreshSchemaJpaTest {
    @MockitoBean TransactionResultClient transactions;
    @Autowired ChatRepository repository;

    @Test
    void currentJpaAndRepositoryWorkWithoutLegacyColumns() {
        OpenChatResponse chat = repository.open("fresh-owner", "0901234567");
        assertThat(repository.history(chat.getChatId(), "fresh-owner", 20, null).getItems())
                .hasSize(1);
    }
}
