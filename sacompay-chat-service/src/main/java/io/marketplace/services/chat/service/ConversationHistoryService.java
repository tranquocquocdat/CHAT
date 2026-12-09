package io.marketplace.services.chat.service;

import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.ChatMessage.RoleEnum;
import io.marketplace.services.chat.repository.ChatRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ConversationHistoryService {
    private final ChatRepository chatRepository;

    public List<ChatMessage> load(String chatId, String customerId, ChatMessage current) {
        List<ChatMessage> history = new ArrayList<>();
        int turns = 0;
        for (ChatMessage message : chatRepository.previousMessages(chatId, customerId, current)) {
            if (message.getTransaction() != null
                    || (message.getRole() != RoleEnum.USER && message.getRole() != RoleEnum.SAMI)) {
                continue;
            }
            history.add(message);
            if (message.getRole() == RoleEnum.USER && ++turns == AiContract.HISTORY_USER_TURNS) {
                break;
            }
        }
        while (!history.isEmpty() && history.getLast().getRole() != RoleEnum.USER) {
            history.removeLast();
        }
        Collections.reverse(history);
        return List.copyOf(history);
    }
}
