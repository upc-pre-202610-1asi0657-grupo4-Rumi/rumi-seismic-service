package com.rumi.seismiccorrelation.infrastructure.persistence.jpa;

import com.rumi.seismiccorrelation.domain.model.FeedSyncStatus;
import com.rumi.seismiccorrelation.domain.repository.FeedSyncStatusRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class JpaFeedSyncStatusRepository implements FeedSyncStatusRepository {

    private final SpringDataFeedSyncStatusRepository springDataRepository;

    public JpaFeedSyncStatusRepository(SpringDataFeedSyncStatusRepository springDataRepository) {
        this.springDataRepository = springDataRepository;
    }

    @Override
    public Optional<FeedSyncStatus> find(String feed) {
        return springDataRepository.findById(feed).map(FeedSyncStatusEntity::toDomain);
    }

    @Override
    public FeedSyncStatus save(FeedSyncStatus status) {
        return springDataRepository.save(FeedSyncStatusEntity.fromDomain(status)).toDomain();
    }
}
