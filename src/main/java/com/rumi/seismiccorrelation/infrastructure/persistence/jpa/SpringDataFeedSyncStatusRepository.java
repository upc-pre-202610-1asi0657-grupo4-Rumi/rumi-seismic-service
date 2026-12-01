package com.rumi.seismiccorrelation.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataFeedSyncStatusRepository extends JpaRepository<FeedSyncStatusEntity, String> {
}
