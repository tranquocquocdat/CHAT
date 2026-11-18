package vn.sacompay.chat.persistence;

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

    @Builder
    public ChatSessionEntity(String chatId, String ownerId) {
        this.chatId = chatId;
        this.ownerId = ownerId;
        this.state = "ACTIVE";
        this.nextSeq = 2;
    }
}
