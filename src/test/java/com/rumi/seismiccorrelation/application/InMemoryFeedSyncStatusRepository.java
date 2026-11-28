package com.rumi.seismiccorrelation.application;

import com.rumi.seismiccorrelation.domain.model.FeedSyncStatus;
import com.rumi.seismiccorrelation.domain.repository.FeedSyncStatusRepository;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

class InMemoryFeedSyncStatusRepository implements FeedSyncStatusRepository {

    private final Map<String, FeedSyncStatus> statuses = new HashMap<>();

    @Override
    public Optional<FeedSyncStatus> find(String feed) {
        return Optional.ofNullable(statuses.get(feed));
    }

    @Override
    public FeedSyncStatus save(FeedSyncStatus status) {
        statuses.put(status.feed(), status);
        return status;
    }
}
