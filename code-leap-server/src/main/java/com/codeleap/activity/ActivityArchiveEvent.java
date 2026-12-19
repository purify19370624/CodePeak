package com.codeleap.activity;

import java.time.Instant;
import java.time.LocalDate;

public record ActivityArchiveEvent(
        String eventId,
        long userId,
        LocalDate activityDate,
        int delta,
        Instant occurredAt) {
}
