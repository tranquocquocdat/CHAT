package io.marketplace.services.chat.entity;

import jakarta.persistence.*;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@IdClass(MessageKey.class)
@Table(
        name = "chat_message",
        indexes =
                @Index(
                        name = "ix_chat_message_timeline",
                        columnList = "chat_id,created_at,message_id"))
public class ChatMessageEntity extends AssignedIdEntity<MessageKey> {
    @Override
    public MessageKey getId() {
        return new MessageKey(chatId, messageId);
    }

    @Id
    @Column(name = "message_id", length = 64, nullable = false)
    private String messageId;

    @Id
    @Column(name = "chat_id", length = 64, nullable = false)
    private String chatId;

    @Column(name = "created_at", nullable = false)
    private long createdAt;

    @Lob
    @Column(name = "body_json", nullable = false)
    private String bodyJson;

    @Builder
    public ChatMessageEntity(String messageId, String chatId, long createdAt, String bodyJson) {
        this.messageId = messageId;
        this.chatId = chatId;
        this.createdAt = createdAt;
        this.bodyJson = bodyJson;
    }
}
