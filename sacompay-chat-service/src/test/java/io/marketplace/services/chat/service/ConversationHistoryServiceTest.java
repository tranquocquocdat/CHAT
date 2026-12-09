package io.marketplace.services.chat.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.repository.ChatRepository;

import org.junit.jupiter.api.Test;

import java.util.List;

class ConversationHistoryServiceTest {
    ChatMessage message(String id, ChatMessage.RoleEnum role) {
        return new ChatMessage(id, role, "2026-12-08T00:00:00Z", null).text(id);
    }

    @Test
    void selectsTwoCompleteUserTurnsAndExcludesResultRoles() {
        ChatRepository repository = mock(ChatRepository.class);
        ChatMessage current = message("current", ChatMessage.RoleEnum.USER);
        when(repository.previousMessages("chat", "owner", current))
                .thenReturn(
                        List.of(
                                message("result", ChatMessage.RoleEnum.TRANSFER_SYSTEM),
                                message("s2", ChatMessage.RoleEnum.SAMI),
                                message("u2", ChatMessage.RoleEnum.USER),
                                message("s1", ChatMessage.RoleEnum.SAMI),
                                message("u1", ChatMessage.RoleEnum.USER),
                                message("s0", ChatMessage.RoleEnum.SAMI),
                                message("u0", ChatMessage.RoleEnum.USER)));
        List<ChatMessage> history =
                new ConversationHistoryService(repository).load("chat", "owner", current);
        assertThat(history)
                .extracting(ChatMessage::getMessageId)
                .containsExactly("u1", "s1", "u2", "s2");
        verify(repository).previousMessages("chat", "owner", current);
    }

    @Test
    void dropsIncompleteOldBoundaryAndPreservesRepositoryFailure() {
        ChatRepository repository = mock(ChatRepository.class);
        ChatMessage current = message("current", ChatMessage.RoleEnum.USER);
        when(repository.previousMessages("chat", "owner", current))
                .thenReturn(
                        List.of(
                                message("s", ChatMessage.RoleEnum.SAMI),
                                message("u", ChatMessage.RoleEnum.USER),
                                message("old", ChatMessage.RoleEnum.SAMI)));
        assertThat(new ConversationHistoryService(repository).load("chat", "owner", current))
                .extracting(ChatMessage::getMessageId)
                .containsExactly("u", "s");
        when(repository.previousMessages("chat", "other", current))
                .thenThrow(new IllegalArgumentException("owner"));
        assertThatThrownBy(
                        () ->
                                new ConversationHistoryService(repository)
                                        .load("chat", "other", current))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("owner");
    }
}
