package vn.sacompay.chat.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface TransferDraftJpaRepository extends JpaRepository<TransferDraftEntity, String> {
    Optional<TransferDraftEntity> findByDraftIdAndChatId(String draftId, String chatId);

    @Modifying(flushAutomatically = true)
    @Transactional
    @Query(
            "update TransferDraftEntity d set d.version=:version,d.bodyJson=:body where d.draftId=:id and d.chatId=:chat and d.version=:expected")
    int updateDraft(
            @Param("id") String id,
            @Param("chat") String chat,
            @Param("expected") int expectedVersion,
            @Param("version") int newVersion,
            @Param("body") String body);
}
