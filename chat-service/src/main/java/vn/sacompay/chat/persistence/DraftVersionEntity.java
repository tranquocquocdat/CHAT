package vn.sacompay.chat.persistence;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serial;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "transfer_draft_version")
@IdClass(DraftVersionEntity.Key.class)
public class DraftVersionEntity extends AssignedIdEntity<DraftVersionEntity.Key> {
    @Override
    public Key getId() {
        return new Key(draftId, version);
    }

    @Id
    @Column(name = "draft_id", length = 64, nullable = false)
    private String draftId;

    @Id
    @Column(name = "version", nullable = false)
    private int version;

    @Column(name = "chat_id", length = 64, nullable = false)
    private String chatId;

    @Lob
    @Column(name = "body_json", nullable = false)
    private String bodyJson;

    @Builder
    public DraftVersionEntity(String draftId, int version, String chatId, String bodyJson) {
        this.draftId = draftId;
        this.version = version;
        this.chatId = chatId;
        this.bodyJson = bodyJson;
    }

    @Getter
    @NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class Key implements java.io.Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
        private String draftId;
        private int version;

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key
                    && version == key.version
                    && java.util.Objects.equals(draftId, key.draftId);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(draftId, version);
        }
    }
}
