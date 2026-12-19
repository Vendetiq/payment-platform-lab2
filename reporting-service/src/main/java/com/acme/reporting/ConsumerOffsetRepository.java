package com.acme.reporting;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsumerOffsetRepository extends JpaRepository<ConsumerOffsetEntity, String> {
}
