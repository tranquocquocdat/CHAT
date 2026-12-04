package io.marketplace.services.chat.common.security;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.marketplace.services.chat.client.transaction.TransactionResultClient;
import io.marketplace.services.chat.repository.ChatSessionJpaRepository;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:customer-isolation;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
            "chat.security.mode=jwt"
        })
@AutoConfigureMockMvc
@ActiveProfiles("local")
class CustomerSessionIsolationTest {
    @MockitoBean TransactionResultClient transactionResultClient;

    @Autowired MockMvc mvc;
    @Autowired Json json;
    @Autowired ChatSessionJpaRepository sessions;
    @MockitoBean JwtDecoder decoder;

    private Jwt customer(String token, String customerId) {
        return Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .subject("unrelated-subject")
                .claim("customerId", customerId)
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
    }

    @Test
    void persistsTheVerifiedCustomerAndEnforcesSessionIsolation() throws Exception {
        when(decoder.decode("alice-token")).thenReturn(customer("alice-token", "customer-001"));
        when(decoder.decode("bob-token")).thenReturn(customer("bob-token", "customer-002"));
        when(decoder.decode("refreshed-alice-token"))
                .thenReturn(customer("refreshed-alice-token", "customer-001"));
        var response =
                mvc.perform(
                                post("/sami/v1/chats")
                                        .header("Authorization", "Bearer alice-token")
                                        .header("X-CustomerId", "customer-002")
                                        .contentType("application/json")
                                        .content("{\"customerId\":\"customer-002\"}"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse();
        String chat = json.node(response.getContentAsString()).path("chatId").asText();
        assertThat(sessions.findById(chat).orElseThrow().getCustomerId()).isEqualTo("customer-001");
        mvc.perform(
                        get("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer bob-token"))
                .andExpect(status().isNotFound());
        mvc.perform(
                        get("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer alice-token"))
                .andExpect(status().isOk());
        mvc.perform(
                        get("/sami/v1/chats/" + chat + "/messages")
                                .header("Authorization", "Bearer refreshed-alice-token"))
                .andExpect(status().isOk());
    }
}
