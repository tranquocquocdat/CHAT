package io.marketplace.services.chat.entity;

import jakarta.persistence.*;

import lombok.*;

/** One mutable current row per draft; historical snapshots belong to messages. */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "transfer_draft")
public class TaskDraftEntity extends AssignedIdEntity<String> {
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

    @Column(name = "task_type", length = 32, nullable = false)
    private String taskType;

    @Override
    public String getId() {
        return draftId;
    }

    @Builder
    public TaskDraftEntity(
            String draftId, String chatId, int version, String bodyJson, String taskType) {
        this.draftId = draftId;
        this.chatId = chatId;
        this.version = version;
        this.bodyJson = bodyJson;
        this.taskType = taskType;
    }
}
