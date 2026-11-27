package com.mercatus.customer.infrastructure.identity.outbox;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface IdentityCommandJpaRepository extends JpaRepository<IdentityCommandEntity, UUID> {

    @Query("""
            select c from IdentityCommandEntity c
            where c.status = com.mercatus.customer.infrastructure.identity.outbox.IdentityCommandStatus.PENDING
            order by c.createdAt, c.id
            """)
    List<IdentityCommandEntity> findPending(Pageable page);
}
