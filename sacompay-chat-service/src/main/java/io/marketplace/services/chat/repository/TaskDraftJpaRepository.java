package io.marketplace.services.chat.repository;

import io.marketplace.services.chat.entity.TaskDraftEntity;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Transactional(readOnly = true)
public interface TaskDraftJpaRepository extends JpaRepository<TaskDraftEntity, String> {
    Optional<TaskDraftEntity> findByDraftIdAndChatId(String draftId, String chatId);

    @Modifying(flushAutomatically = true)
    @Transactional
    @Query(
            "update TaskDraftEntity d set d.version=:version,d.bodyJson=:body where d.draftId=:id and d.chatId=:chat and d.version=:expected")
    int updateDraft(
            @Param("id") String draftId,
            @Param("chat") String chatId,
            @Param("expected") int expectedVersion,
            @Param("version") int newVersion,
            @Param("body") String body);
}
