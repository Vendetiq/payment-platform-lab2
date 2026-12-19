package com.acme.pay.payments.internal;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface PaymentEventRepository extends JpaRepository<PaymentEventRecord, Long> {

    @Query("""
        SELECT e FROM PaymentEventRecord e
        WHERE e.id > :after AND e.occurredAt <= :cutoff
        ORDER BY e.id ASC
    """)
    List<PaymentEventRecord> findFeed(@Param("after") long after,
                                      @Param("cutoff") Instant cutoff,
                                      Pageable pageable);
}
