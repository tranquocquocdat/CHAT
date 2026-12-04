package io.marketplace.services.chat.entity;

import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;

import org.springframework.data.domain.Persistable;

/** Distinguishes new assigned IDs from loaded rows so inserts never silently become merges. */
@MappedSuperclass
public abstract class AssignedIdEntity<ID> implements Persistable<ID> {
    @Transient private boolean newEntity = true;

    @Override
    public boolean isNew() {
        return newEntity;
    }

    @PostLoad
    @PostPersist
    protected void markPersisted() {
        newEntity = false;
    }
}
