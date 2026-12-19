package com.codeleap.problem.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import com.codeleap.problem.dto.DailyProblemOptionVO;
import com.codeleap.problem.dto.DailyProblemRow;
import com.codeleap.problem.dto.DailyProblemVO;
import com.codeleap.problem.dto.DailyRecommendationConfig;
import com.codeleap.problem.dto.DailyRecommendationConfigRow;
import com.codeleap.problem.mapper.DailyRecommendationMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/** Online reader: Redis first, MySQL fallback, then previous/default config. Never runs the aggregation. */
@Service
public class DailyProblemService {

    private static final Logger log = LoggerFactory.getLogger(DailyProblemService.class);

    private final DailyRecommendationMapper mapper;
    private final DailyRecommendationCandidateService candidateService;
    private final DailyRecommendationCacheService cacheService;
    private final Clock clock;
    private final int defaultLimit;
    private final int minLimit;
    private final int maxLimit;

    public DailyProblemService(
            DailyRecommendationMapper mapper,
            DailyRecommendationCandidateService candidateService,
            DailyRecommendationCacheService cacheService,
            Clock clock,
            @Value("${problem.daily-recommend.default-limit:1}") int defaultLimit,
            @Value("${problem.daily-recommend.min-limit:1}") int minLimit,
            @Value("${problem.daily-recommend.max-limit:5}") int maxLimit) {
        this.mapper = mapper;
        this.candidateService = candidateService;
        this.cacheService = cacheService;
        this.clock = clock;
        this.minLimit = Math.max(1, minLimit);
        this.maxLimit = Math.max(this.minLimit, maxLimit);
        this.defaultLimit = clamp(defaultLimit);
    }

    public DailyProblemVO daily() {
        LocalDate today = LocalDate.now(clock);
        DailyRecommendationCacheService.CacheSnapshot cached = cacheService.read(today);
        if (cached != null && cached.candidates() != null && !cached.candidates().isEmpty()) {
            return sample(today, cached.config(), cached.candidates(), "REDIS");
        }

        DailyRecommendationConfig todayConfig = readConfig(today, false);
        if (todayConfig != null) {
            List<DailyProblemRow> candidates = readPublishedCandidates();
            if (!candidates.isEmpty()) {
                return sample(today, todayConfig, candidates, "MYSQL");
            }
        }

        DailyRecommendationConfig previous = readConfig(today, true);
        List<DailyProblemRow> candidates = readPublishedCandidates();
        if (candidates.isEmpty()) {
            return null;
        }
        int limitN = previous == null ? defaultLimit : clamp(previous.limitN());
        String mode = previous == null ? DailyProblemVO.COLD_START : DailyProblemVO.REUSE_PREVIOUS;
        LocalDate sourceDate = previous == null ? today.minusDays(1) : previous.configDate();
        DailyRecommendationConfig fallback = new DailyRecommendationConfig(today, limitN,
            previous == null ? 0L : previous.yesterdaySubmissions(), mode,
            previous == null ? null : previous.limitN(), sourceDate, candidates.size());
        return sample(today, fallback, candidates, "MYSQL_FALLBACK");
    }

    private DailyRecommendationConfig readConfig(LocalDate today, boolean previous) {
        try {
            DailyRecommendationConfigRow row = previous
                ? mapper.selectPreviousConfig(today)
                : mapper.selectConfigByDate(today);
            return row == null ? null : DailyRecommendationConfig.from(row);
        } catch (DataAccessException error) {
            log.warn("Daily recommendation config table is unavailable; using fallback for {}: {}",
                today, error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
            return null;
        }
    }

    private List<DailyProblemRow> readPublishedCandidates() {
        try {
            return candidateService.loadPublished();
        } catch (DataAccessException error) {
            log.warn("Unable to read daily recommendation candidate pool: {}",
                error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
            return List.of();
        }
    }

    private DailyProblemVO sample(LocalDate today, DailyRecommendationConfig config,
                                  List<DailyProblemRow> candidates, String source) {
        List<DailyProblemRow> shuffled = new ArrayList<>(candidates);
        Collections.shuffle(shuffled, new Random(today.toEpochDay()));
        int limitN = clamp(config.limitN());
        List<DailyProblemOptionVO> selected = shuffled.stream()
            .limit(Math.min(limitN, shuffled.size()))
            .map(DailyProblemOptionVO::of)
            .toList();
        DailyProblemOptionVO first = selected.get(0);
        return new DailyProblemVO(first.id(), first.problemNo(), first.title(), first.difficulty(), first.type(), first.tags(),
            config.yesterdaySubmissions(), config.algorithmMode(), today, config.sourceDate(),
            limitN, selected, source);
    }

    private int clamp(int value) {
        return Math.min(maxLimit, Math.max(minLimit, value));
    }
}
