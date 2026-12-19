package com.codeleap.activity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class ActivityArchiveServiceTests {

    @Autowired
    private ActivityArchiveService archiveService;

    @Autowired
    private ActivityArchiveMapper archiveMapper;

    @Test
    void replaysAreIdempotentAndOnlyFirstDeliveryIncrementsDailyAggregate() {
        long userId = 900_000L + Math.floorMod(System.nanoTime(), 90_000L);
        LocalDate date = LocalDate.of(2026, 12, 19);
        ActivityArchiveEvent event = new ActivityArchiveEvent(
            "submission:" + UUID.randomUUID(), userId, date, 2, Instant.parse("2026-12-19T04:00:00Z"));

        ActivityArchiveService.ArchiveResult first = archiveService.archive(List.of(event));
        ActivityArchiveService.ArchiveResult replay = archiveService.archive(List.of(event));

        assertThat(first.inserted()).isEqualTo(1);
        assertThat(first.duplicated()).isZero();
        assertThat(replay.inserted()).isZero();
        assertThat(replay.duplicated()).isEqualTo(1);
        List<ActivityDailyRow> rows = archiveMapper.selectDailyRange(userId, date, date);
        assertThat(rows).singleElement()
            .extracting(ActivityDailyRow::getActivityCount)
            .isEqualTo(2);
    }
}
