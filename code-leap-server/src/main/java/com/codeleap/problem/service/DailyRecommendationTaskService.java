package com.codeleap.problem.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.codeleap.problem.dto.DailyProblemRow;
import com.codeleap.problem.dto.DailyProblemStatRow;
import com.codeleap.problem.dto.DailyProblemVO;
import com.codeleap.problem.dto.DailyRecommendationConfig;
import com.codeleap.problem.dto.DailyRecommendationConfigRow;
import com.codeleap.problem.dto.DailyRecommendationPlan;
import com.codeleap.problem.mapper.DailyRecommendationMapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DailyRecommendationTaskService {

    private final DailyRecommendationMapper mapper;
    private final DailyRecommendationCandidateService candidateService;
    private final Clock clock;
    private final int defaultLimit;
    private final int minLimit;
    private final int maxLimit;
    private final int volumePerSlot;
    private final double smoothingFactor;

    public DailyRecommendationTaskService(
            DailyRecommendationMapper mapper,
            DailyRecommendationCandidateService candidateService,
            Clock clock,
            @Value("${problem.daily-recommend.default-limit:1}") int defaultLimit,
            @Value("${problem.daily-recommend.min-limit:1}") int minLimit,
            @Value("${problem.daily-recommend.max-limit:5}") int maxLimit,
            @Value("${problem.daily-recommend.volume-per-slot:20}") int volumePerSlot,
            @Value("${problem.daily-recommend.smoothing-factor:0.3}") double smoothingFactor) {
        this.mapper = mapper;
        this.candidateService = candidateService;
        this.clock = clock;
        this.minLimit = Math.max(1, minLimit);
        this.maxLimit = Math.max(this.minLimit, maxLimit);
        this.defaultLimit = clamp(defaultLimit);
        this.volumePerSlot = Math.max(1, volumePerSlot);
        this.smoothingFactor = Math.min(1.0, Math.max(0.0, smoothingFactor));
    }

    @Transactional
    public DailyRecommendationPlan rebuild(LocalDate configDate) {
        LocalDate statDate = configDate.minusDays(1);
        LocalDateTime startTime = statDate.atStartOfDay(clock.getZone()).toLocalDateTime();
        LocalDateTime endTime = configDate.atStartOfDay(clock.getZone()).toLocalDateTime();
        long sourceSubmissions = mapper.countSubmissions(startTime, endTime);
        List<DailyProblemStatRow> stats = mapper.selectProblemStats(startTime, endTime);
        long aggregatedSubmissions = stats.stream()
            .mapToLong(row -> row.getSubmissionCount() == null ? 0L : row.getSubmissionCount())
            .sum();

        DailyRecommendationConfigRow previousRow = mapper.selectPreviousConfig(configDate);
        DailyRecommendationConfig previous = previousRow == null ? null : DailyRecommendationConfig.from(previousRow);
        int previousLimit = previous == null ? defaultLimit : clamp(previous.limitN());

        int limitN;
        String mode;
        LocalDate sourceDate;
        if (sourceSubmissions == 0) {
            limitN = defaultLimit;
            mode = DailyProblemVO.COLD_START;
            sourceDate = statDate;
        } else if (stats.isEmpty() || aggregatedSubmissions != sourceSubmissions) {
            // Aggregation is incomplete: do not publish partial stats. Keep the latest valid limit.
            limitN = previousLimit;
            mode = DailyProblemVO.REUSE_PREVIOUS;
            sourceDate = previous == null ? statDate : previous.configDate();
        } else {
            for (DailyProblemStatRow row : stats) {
                mapper.upsertDailyStat(statDate, row.getProblemId(),
                    row.getSubmissionCount() == null ? 0L : row.getSubmissionCount(),
                    row.getUserCount() == null ? 0L : row.getUserCount());
            }
            int rawTarget = clamp((int) Math.ceil(sourceSubmissions / (double) volumePerSlot));
            int smoothed = (int) Math.round(previousLimit * (1.0 - smoothingFactor)
                + rawTarget * smoothingFactor);
            limitN = clamp(smoothed);
            mode = DailyProblemVO.YESTERDAY_TOP;
            sourceDate = statDate;
        }

        List<DailyProblemRow> candidates = candidateService.loadPublished();
        if (DailyProblemVO.YESTERDAY_TOP.equals(mode)) {
            Map<Long, Long> submissionCounts = new HashMap<>();
            for (DailyProblemStatRow row : stats) {
                submissionCounts.put(row.getProblemId(),
                    row.getSubmissionCount() == null ? 0L : row.getSubmissionCount());
            }
            candidates = candidates.stream()
                .sorted(Comparator
                    .comparingLong((DailyProblemRow row) -> submissionCounts.getOrDefault(row.getId(), 0L))
                    .reversed()
                    .thenComparing(DailyProblemRow::getId))
                .toList();
        }
        mapper.upsertConfig(configDate, limitN, sourceSubmissions, mode,
            previous == null ? null : previous.limitN(), sourceDate, candidates.size());
        DailyRecommendationConfig config = new DailyRecommendationConfig(configDate, limitN,
            sourceSubmissions, mode, previous == null ? null : previous.limitN(), sourceDate, candidates.size());
        return new DailyRecommendationPlan(config, List.copyOf(candidates));
    }

    private int clamp(int value) {
        return Math.min(maxLimit, Math.max(minLimit, value));
    }
}
