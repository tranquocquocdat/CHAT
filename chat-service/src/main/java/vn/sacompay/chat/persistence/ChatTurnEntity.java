package vn.sacompay.chat.persistence;

import jakarta.persistence.*;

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

    @Column(name = "base_version", nullable = false)
    private int baseVersion;

    @Column(name = "user_message_id", length = 64, nullable = false)
    private String userMessageId;

    @Lob
    @Column(name = "replay_json")
    private String replayJson;

    protected ChatTurnEntity() {}

    public ChatTurnEntity(
            String turnId,
            String chatId,
            String clientMessageId,
            String payloadHash,
            String attemptToken,
            long deadline,
            int baseVersion,
            String userMessageId) {
        this.turnId = turnId;
        this.chatId = chatId;
        this.clientMessageId = clientMessageId;
        this.payloadHash = payloadHash;
        this.state = "PROCESSING";
        this.attemptToken = attemptToken;
        this.deadline = deadline;
        this.baseVersion = baseVersion;
        this.userMessageId = userMessageId;
    }

    public String getTurnId() {
        return turnId;
    }

    public String getChatId() {
        return chatId;
    }

    public String getClientMessageId() {
        return clientMessageId;
    }

    public String getPayloadHash() {
        return payloadHash;
    }

    public String getState() {
        return state;
    }

    public String getAttemptToken() {
        return attemptToken;
    }

    public long getDeadline() {
        return deadline;
    }

    public int getBaseVersion() {
        return baseVersion;
    }

    public String getUserMessageId() {
        return userMessageId;
    }

    public String getReplayJson() {
        return replayJson;
    }
}
