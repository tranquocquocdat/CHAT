package io.marketplace.services.chat.repository;

import io.marketplace.services.chat.entity.ChatSessionEntity;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Transactional(readOnly = true)
public interface ChatSessionJpaRepository extends JpaRepository<ChatSessionEntity, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ChatSessionEntity s where s.chatId=:id")
    Optional<ChatSessionEntity> findByIdForUpdate(@Param("id") String chatId);

    @Modifying(flushAutomatically = true)
    @Transactional
    @Query("update ChatSessionEntity s set s.state='CLOSED' where s.chatId=:id")
    int closeSession(@Param("id") String chatId);

    @Modifying(flushAutomatically = true)
    @Transactional
    @Query("update ChatSessionEntity s set s.currentDraftId=:draft where s.chatId=:id")
    int pointToDraft(@Param("id") String chatId, @Param("draft") String draftId);
}
