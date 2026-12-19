package com.codeleap.activity;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActivityArchiveService {

    private final ActivityArchiveMapper mapper;

    public ActivityArchiveService(ActivityArchiveMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * The event log and daily aggregate are changed in one transaction. A message replayed after
     * the database commit but before XACK is ignored by the event log, so the aggregate stays exact.
     */
    @Transactional
    public ArchiveResult archive(List<ActivityArchiveEvent> events) {
        int inserted = 0;
        for (ActivityArchiveEvent event : events) {
            if (event.delta() <= 0) {
                continue;
            }
            int firstDelivery = mapper.insertEventIfAbsent(event.eventId(), event.userId(),
                event.activityDate(), event.delta(), event.occurredAt());
            if (firstDelivery == 1) {
                mapper.incrementDaily(event.userId(), event.activityDate(), event.delta());
                inserted++;
            }
        }
        return new ArchiveResult(events.size(), inserted, events.size() - inserted);
    }

    public record ArchiveResult(int received, int inserted, int duplicated) {
    }
}
