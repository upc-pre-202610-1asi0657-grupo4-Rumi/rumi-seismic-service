package com.rumi.seismiccorrelation.domain.repository;

import com.rumi.seismiccorrelation.domain.model.FeedSyncStatus;

import java.util.Optional;

public interface FeedSyncStatusRepository {

    Optional<FeedSyncStatus> find(String feed);

    FeedSyncStatus save(FeedSyncStatus status);
}
