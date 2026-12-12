package br.com.oficina.osservice.messaging.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

interface OutboxJpaRepository extends JpaRepository<OutboxJpaEntity, Long> {

    /**
     * Próximo lote do relay. {@code SKIP LOCKED}: outra réplica pula as linhas já travadas. O {@code NOT EXISTS}
     * deixa passar só a pendente mais antiga de cada grupo FIFO; enquanto ela estiver PENDING (inclusive em backoff
     * ou travada por outra réplica), as seguintes do mesmo grupo esperam.
     */
    @Query(value = """
            SELECT o.* FROM outbox o
            WHERE o.status = 'PENDING'
              AND o.next_attempt_at <= :now
              AND NOT EXISTS (SELECT 1 FROM outbox p
                              WHERE p.message_group_id = o.message_group_id
                                AND p.status = 'PENDING'
                                AND p.id < o.id)
            ORDER BY o.id
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxJpaEntity> lockNextBatch(@Param("now") Instant now, @Param("limit") int limit);

    @Modifying
    @Query("DELETE FROM OutboxJpaEntity o WHERE o.status = br.com.oficina.osservice.messaging.domain.OutboxStatus.SENT "
            + "AND o.sentAt < :limit")
    int deleteSentBefore(@Param("limit") Instant limit);
}
