package vn.sacompay.chat.persistence;

import jakarta.persistence.*;
import lombok.*;

/** One mutable current row per draft; historical snapshots belong to messages. */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "transfer_draft")
public class TransferDraftEntity extends AssignedIdEntity<String> {
    @Id
    @Column(name = "draft_id", length = 64, nullable = false)
    private String draftId;

    @Column(name = "chat_id", length = 64, nullable = false)
    private String chatId;

    @Column(name = "version", nullable = false)
    private int version;

    @Lob
    @Column(name = "body_json", nullable = false)
    private String bodyJson;

    @Override
    public String getId() {
        return draftId;
    }

    @Builder
    public TransferDraftEntity(String draftId, String chatId, int version, String bodyJson) {
        this.draftId = draftId;
        this.chatId = chatId;
        this.version = version;
        this.bodyJson = bodyJson;
    }
}
