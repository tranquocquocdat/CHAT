package vn.sacompay.chat.persistence;

import jakarta.persistence.*;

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
    private String ownerId;

    @Column(name = "state", length = 16, nullable = false)
    private String state;

    @Column(name = "next_seq", nullable = false)
    private long nextSeq;

    @Column(name = "draft_version", nullable = false)
    private int draftVersion;

    @Lob
    @Column(name = "draft_json")
    private String draftJson;

    @Column(name = "image_failures", nullable = false)
    private int imageFailures;

    protected ChatSessionEntity() {}

    public ChatSessionEntity(String chatId, String ownerId) {
        this.chatId = chatId;
        this.ownerId = ownerId;
        this.state = "ACTIVE";
        this.nextSeq = 2;
    }

    public String getChatId() {
        return chatId;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public String getState() {
        return state;
    }

    public long getNextSeq() {
        return nextSeq;
    }

    public int getDraftVersion() {
        return draftVersion;
    }

    public String getDraftJson() {
        return draftJson;
    }

    public int getImageFailures() {
        return imageFailures;
    }
}
