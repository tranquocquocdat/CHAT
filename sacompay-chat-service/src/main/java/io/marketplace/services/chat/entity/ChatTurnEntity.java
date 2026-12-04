package io.marketplace.services.chat.entity;

import io.marketplace.services.chat.common.constant.TurnState;

import jakarta.persistence.*;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "chat_turn",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uq_turn_client",
                        columnNames = {"chat_id", "client_message_id"}),
        indexes = @Index(name = "ix_turn_pending", columnList = "chat_id,state,deadline"))
public class ChatTurnEntity extends AssignedIdEntity<String> {
    @Override
    public String getId() {
        return turnId;
    }

    @Id
    @Column(name = "turn_id", length = 64, nullable = false)
    private String turnId;

    @Column(name = "chat_id", length = 64, nullable = false)
    private String chatId;

    @Column(name = "client_message_id", length = 128, nullable = false)
    private String clientMessageId;

    @Column(name = "payload_hash", length = 64, nullable = false)
    private String payloadHash;

    @Column(name = "state", length = 16, nullable = false)
    private String state;

    @Column(name = "attempt_token", length = 64, nullable = false)
    private String attemptToken;

    @Column(name = "deadline", nullable = false)
    private long deadline;

    @Column(name = "base_draft_id", length = 64)
    private String baseDraftId;

    @Column(name = "base_version", nullable = false)
    private int baseVersion;

    @Column(name = "user_message_id", length = 64)
    private String userMessageId;

    @Column(name = "operation", length = 24, nullable = false)
    private String operation = "MESSAGE";

    @Column(name = "transaction_key", length = 200, unique = true)
    private String transactionKey;

    public void lifecycle(String operation, String transactionKey) {
        this.operation = operation;
        this.transactionKey = transactionKey;
    }

    @Lob
    @Column(name = "replay_json")
    private String replayJson;

    public ChatTurnEntity(
            String turnId,
            String chatId,
            String clientMessageId,
            String payloadHash,
            String attemptToken,
            long deadline,
            int baseVersion,
            String userMessageId) {
        this(
                turnId,
                chatId,
                clientMessageId,
                payloadHash,
                attemptToken,
                deadline,
                null,
                baseVersion,
                userMessageId);
    }

    @Builder
    public ChatTurnEntity(
            String turnId,
            String chatId,
            String clientMessageId,
            String payloadHash,
            String attemptToken,
            long deadline,
            String baseDraftId,
            int baseVersion,
            String userMessageId) {
        this.turnId = turnId;
        this.chatId = chatId;
        this.clientMessageId = clientMessageId;
        this.payloadHash = payloadHash;
        this.state = TurnState.PENDING.name();
        this.attemptToken = attemptToken;
        this.deadline = deadline;
        this.baseDraftId = baseDraftId;
        this.baseVersion = baseVersion;
        this.userMessageId = userMessageId;
    }
}
