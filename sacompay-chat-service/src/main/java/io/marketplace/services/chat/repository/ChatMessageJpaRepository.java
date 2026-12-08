package io.marketplace.services.chat.repository;

import io.marketplace.services.chat.entity.ChatMessageEntity;
import io.marketplace.services.chat.entity.MessageKey;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Transactional(readOnly = true)
public interface ChatMessageJpaRepository extends JpaRepository<ChatMessageEntity, MessageKey> {
    @Modifying
    @Query(
            "update ChatMessageEntity m set m.bodyJson=:body where m.chatId=:chat and m.messageId=:message")
    int updateBody(
            @Param("chat") String chatId,
            @Param("message") String message,
            @Param("body") String body);

    Optional<ChatMessageEntity> findByMessageIdAndChatId(String messageId, String chatId);

    boolean existsByMessageIdAndChatIdAndCreatedAt(String messageId, String chatId, long createdAt);

    @Query("select max(m.createdAt) from ChatMessageEntity m where m.chatId=:chat")
    Long latestTimestamp(@Param("chat") String chatId);

    @Query(
            "select m from ChatMessageEntity m where m.chatId=:chat and (m.createdAt < :time or (m.createdAt = :time and m.messageId < :id)) order by m.createdAt desc,m.messageId desc")
    List<ChatMessageEntity> before(
            @Param("chat") String chatId,
            @Param("time") long beforeCreatedAt,
            @Param("id") String beforeMessageId,
            Pageable pageable);
}
