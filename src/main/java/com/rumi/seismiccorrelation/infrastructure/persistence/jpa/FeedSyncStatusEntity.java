package com.rumi.seismiccorrelation.infrastructure.persistence.jpa;

import com.rumi.seismiccorrelation.domain.model.FeedSyncStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** One row per external feed (today only IGP-CENSIS) with the result of its last synchronizations. */
@Entity
@Table(name = "feed_sync_status")
public class FeedSyncStatusEntity {

    static final int ERROR_LENGTH = 200;

    @Id
    @Column(name = "feed", nullable = false, length = 30)
    private String feed;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "last_success_at")
    private Instant lastSuccessAt;

    @Column(name = "consecutive_failures", nullable = false)
    private int consecutiveFailures;

    @Column(name = "last_error", length = ERROR_LENGTH)
    private String lastError;

    protected FeedSyncStatusEntity() {
    }

    static FeedSyncStatusEntity fromDomain(FeedSyncStatus status) {
        FeedSyncStatusEntity entity = new FeedSyncStatusEntity();
        entity.feed = status.feed();
        entity.lastAttemptAt = status.lastAttemptAt();
        entity.lastSuccessAt = status.lastSuccessAt();
        entity.consecutiveFailures = status.consecutiveFailures();
        String error = status.lastError();
        entity.lastError = error == null || error.length() <= ERROR_LENGTH ? error : error.substring(0, ERROR_LENGTH);
        return entity;
    }

    FeedSyncStatus toDomain() {
        return new FeedSyncStatus(feed, lastAttemptAt, lastSuccessAt, consecutiveFailures, lastError);
    }
}
