package io.marketplace.services.chat.entity;

import io.marketplace.services.chat.common.constant.SessionState;

import jakarta.persistence.*;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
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

    @Column(name = "customer_id", length = 64, nullable = false)
    private String customerId;

    @Column(name = "user_name", length = 64)
    private String userName;

    @Column(name = "state", length = 16, nullable = false)
    @Builder.Default
    private String state = SessionState.ACTIVE.name();

    @Column(name = "current_draft_id", length = 64)
    private String currentDraftId;
}
