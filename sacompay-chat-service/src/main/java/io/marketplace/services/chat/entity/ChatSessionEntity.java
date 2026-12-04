package io.marketplace.services.chat.entity;

import io.marketplace.services.chat.common.constant.SessionState;

import jakarta.persistence.*;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "chat_session")
public class ChatSessionEntity extends AssignedIdEntity<String> {
    @Override
    public String getId() {
        return chatId;
    }

    @Id
    @Column(name = "chat_id", length = 64, nullable = false)
    private String chatId;

    @Column(name = "owner_id", length = 64, nullable = false)
    private String customerId;

    @Column(name = "state", length = 16, nullable = false)
    private String state;

    @Column(name = "current_draft_id", length = 64)
    private String currentDraftId;

    @Builder
    public ChatSessionEntity(String chatId, String customerId) {
        this.chatId = chatId;
        this.customerId = customerId;
        this.state = SessionState.ACTIVE.name();
    }
}
