package com.rumi.seismiccorrelation.infrastructure.persistence.jpa;

import com.rumi.seismiccorrelation.domain.model.FeedSyncStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import(JpaFeedSyncStatusRepository.class)
class JpaFeedSyncStatusRepositoryTest {

    static final Instant SYNCED_AT = Instant.parse("2026-11-28T17:46:10Z");

    @Autowired
    private JpaFeedSyncStatusRepository repository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void keepsOneRowPerFeed() {
        repository.save(FeedSyncStatus.never("IGP-CENSIS").succeeded(SYNCED_AT));
        repository.save(FeedSyncStatus.never("IGP-CENSIS").succeeded(SYNCED_AT)
                .failed(SYNCED_AT.plusSeconds(60), "Circuit open: the IGP is not called for now"));
        entityManager.flush();
        entityManager.clear();

        assertThat(repository.find("IGP-CENSIS")).contains(new FeedSyncStatus("IGP-CENSIS",
                SYNCED_AT.plusSeconds(60), SYNCED_AT, 1, "Circuit open: the IGP is not called for now"));
        assertThat(repository.find("OTHER")).isEmpty();
    }

    @Test
    void cutsALongErrorToItsColumn() {
        repository.save(FeedSyncStatus.never("IGP-CENSIS").failed(SYNCED_AT, "x".repeat(500)));
        entityManager.flush();
        entityManager.clear();

        assertThat(repository.find("IGP-CENSIS").orElseThrow().lastError())
                .hasSize(FeedSyncStatusEntity.ERROR_LENGTH);
    }
}
