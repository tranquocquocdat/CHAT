package vn.sacompay.chat.persistence;

import org.springframework.data.jpa.repository.*;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface DraftVersionJpaRepository
        extends JpaRepository<DraftVersionEntity, DraftVersionEntity.Key> {}
