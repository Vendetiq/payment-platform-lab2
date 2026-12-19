package com.acme.reporting;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DailyMerchantStatsRepository extends JpaRepository<DailyMerchantStatsEntity, DailyMerchantStatsId> {
}
