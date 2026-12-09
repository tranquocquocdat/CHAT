package io.marketplace.services.chat.common.security;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.marketplace.services.chat.client.transaction.TransactionResultClient;
import io.marketplace.services.chat.entity.ChatSessionEntity;
import io.marketplace.services.chat.repository.ChatSessionJpaRepository;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
        properties =
                "spring.datasource.url=jdbc:h2:mem:customer-isolation;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles({"local", "h2"})
class CustomerSessionIsolationTest {
    @MockitoBean TransactionResultClient transactionResultClient;
    @Autowired MockMvc mvc;
    @Autowired Json json;
    @Autowired ChatSessionJpaRepository sessions;

    @Test
    void persistsCommonContextAndStillChecksSessionOwnership() throws Exception {
        MockHttpServletResponse response =
                mvc.perform(
                                post("/sami/v1/chats")
                                        .header("X-Test-CustomerId", "customer-001")
                                        .header("X-CustomerId", "forged")
                                        .contentType("application/json")
                                        .content(
                                                "{\"customerId\":\"forged\",\"userName\":\"0999999999\"}"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse();
        String chatId = json.node(response.getContentAsString()).path("chatId").asString();
        ChatSessionEntity session = sessions.findById(chatId).orElseThrow();
        assertThat(session.getCustomerId()).isEqualTo("customer-001");
        assertThat(session.getUserName()).isEqualTo("0901234567");
        mvc.perform(
                        get("/sami/v1/chats/" + chatId + "/messages")
                                .header("X-Test-CustomerId", "customer-002"))
                .andExpect(status().isNotFound());
        mvc.perform(
                        get("/sami/v1/chats/" + chatId + "/messages")
                                .header("X-Test-CustomerId", "customer-001"))
                .andExpect(status().isOk());
    }
}
