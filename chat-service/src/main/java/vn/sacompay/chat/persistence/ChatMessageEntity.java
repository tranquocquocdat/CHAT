package vn.sacompay.chat.persistence;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "chat_message",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uq_message_seq",
                        columnNames = {"chat_id", "seq"}),
        indexes = @Index(name = "ix_chat_message_page", columnList = "chat_id,seq DESC"))
public class ChatMessageEntity extends AssignedIdEntity<String> {
    @Override
    public String getId() {
        return messageId;
    }

    @Id
    @Column(name = "message_id", length = 64, nullable = false)
    private String messageId;

    @Column(name = "chat_id", length = 64, nullable = false)
    private String chatId;

    @Column(name = "seq", nullable = false)
    private long seq;

    @Column(name = "created_at", nullable = false)
    private long createdAt;

    @Lob
    @Column(name = "body_json", nullable = false)
    private String bodyJson;

    @Builder
    public ChatMessageEntity(
            String messageId, String chatId, long seq, long createdAt, String bodyJson) {
        this.messageId = messageId;
        this.chatId = chatId;
        this.seq = seq;
        this.createdAt = createdAt;
        this.bodyJson = bodyJson;
    }
}
