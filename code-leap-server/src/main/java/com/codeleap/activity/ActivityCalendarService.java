package com.codeleap.activity;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import com.codeleap.common.BizException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class ActivityCalendarService {

    private static final Logger log = LoggerFactory.getLogger(ActivityCalendarService.class);

    private final StringRedisTemplate redisTemplate;
    private final ActivityArchiveMapper archiveMapper;
    private final Clock clock;
    private final boolean redisEnabled;
    private final boolean bitmapMode;
    private final int retentionMonths;

    public ActivityCalendarService(
            StringRedisTemplate redisTemplate,
            ActivityArchiveMapper archiveMapper,
            Clock clock,
            @Value("${activity.redis-enabled:true}") boolean redisEnabled,
            @Value("${activity.mode:hash}") String mode,
            @Value("${activity.retention-months:24}") int retentionMonths) {
        this.redisTemplate = redisTemplate;
        this.archiveMapper = archiveMapper;
        this.clock = clock;
        this.redisEnabled = redisEnabled;
        this.bitmapMode = "bitmap".equalsIgnoreCase(mode == null ? "" : mode.trim());
        this.retentionMonths = Math.max(2, retentionMonths);
    }

    public ActivityHeatmapVO heatmap(long userId) {
        return heatmap(userId, null);
    }

    public ActivityHeatmapVO heatmap(long userId, Integer requestedYear) {
        LocalDate today = LocalDate.now(clock);
        int currentYear = today.getYear();
        List<Integer> availableYears = registrationYears(userId, currentYear);
        int selectedYear;
        if (requestedYear == null) {
            selectedYear = currentYear;
        } else {
            if (!availableYears.contains(requestedYear)) {
                throw new BizException(HttpStatus.BAD_REQUEST, "只能查看注册年份及之后的统计");
            }
            selectedYear = requestedYear;
        }
        LocalDate startDate = LocalDate.of(selectedYear, 1, 1);
        LocalDate endDate = selectedYear == currentYear ? today : LocalDate.of(selectedYear, 12, 31);
        Map<LocalDate, Integer> counts = loadCounts(userId, startDate, endDate);
        return summarize(startDate, endDate, counts, selectedYear, availableYears);
    }

    private List<Integer> registrationYears(long userId, int currentYear) {
        Integer registrationYear;
        try {
            registrationYear = archiveMapper.selectUserRegistrationYear(userId);
        } catch (DataAccessException error) {
            log.warn("Unable to read registration year for activity calendar: {}",
                error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
            registrationYear = null;
        }
        int firstYear = registrationYear == null
            ? currentYear
            : Math.min(currentYear, Math.max(1, registrationYear));
        return IntStream.rangeClosed(firstYear, currentYear)
            .boxed()
            .sorted(Comparator.reverseOrder())
            .toList();
    }

    private Map<LocalDate, Integer> loadCounts(long userId, LocalDate startDate, LocalDate endDate) {
        Map<LocalDate, Integer> counts = new HashMap<>();
        if (!redisEnabled) {
            counts.putAll(loadArchive(userId, startDate, endDate));
            return counts;
        }

        Map<YearMonth, Boolean> missingMonths = new LinkedHashMap<>();
        boolean redisAvailable = true;
        YearMonth lastMonth = YearMonth.from(endDate);
        for (YearMonth month = YearMonth.from(startDate); !month.isAfter(lastMonth); month = month.plusMonths(1)) {
            try {
                Map<LocalDate, Integer> monthCounts = bitmapMode
                    ? readBitmapMonth(userId, month)
                    : readHashMonth(userId, month);
                if (monthCounts == null) {
                    missingMonths.put(month, true);
                } else {
                    monthCounts.forEach((date, count) -> {
                        if (!date.isBefore(startDate) && !date.isAfter(endDate)) {
                            counts.merge(date, count, Integer::sum);
                        }
                    });
                }
            } catch (DataAccessException error) {
                redisAvailable = false;
                log.warn("Activity calendar is falling back to MySQL because Redis is unavailable: {}",
                    error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
                break;
            }
        }

        if (!redisAvailable) {
            Map<LocalDate, Integer> archived = loadArchive(userId, startDate, endDate);
            archived.forEach(counts::putIfAbsent);
            return counts;
        }
        if (missingMonths.isEmpty()) {
            return counts;
        }

        // One range query fills every missing Redis month, including empty months, without N+1 SQL.
        Map<LocalDate, Integer> archived = loadArchive(userId, startDate, endDate);
        Map<YearMonth, Map<LocalDate, Integer>> archivedByMonth = new HashMap<>();
        archived.forEach((date, count) -> archivedByMonth
            .computeIfAbsent(YearMonth.from(date), ignored -> new LinkedHashMap<>())
            .put(date, count));
        for (YearMonth month : missingMonths.keySet()) {
            Map<LocalDate, Integer> monthCounts = archivedByMonth.getOrDefault(month, Map.of());
            if (!monthCounts.isEmpty()) {
                replayMonth(userId, month, monthCounts);
                counts.putAll(monthCounts);
            }
        }
        return counts;
    }

    /** Returns null when the monthly Redis key does not exist. */
    private Map<LocalDate, Integer> readHashMonth(long userId, YearMonth month) {
        String key = ActivityRecordingService.activityKey(false, userId, month);
        if (!Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
            return null;
        }
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);
        Map<LocalDate, Integer> result = new LinkedHashMap<>();
        entries.forEach((field, value) -> {
            try {
                int day = Integer.parseInt(field.toString());
                int count = Integer.parseInt(value.toString());
                if (day >= 1 && day <= month.lengthOfMonth() && count > 0) {
                    result.put(month.atDay(day), count);
                }
            } catch (NumberFormatException ignored) {
                log.warn("Ignoring malformed activity hash field {}={}", field, value);
            }
        });
        return result;
    }

    /** Returns null when the monthly Redis key does not exist. */
    private Map<LocalDate, Integer> readBitmapMonth(long userId, YearMonth month) {
        String key = ActivityRecordingService.activityKey(true, userId, month);
        if (!Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
            return null;
        }
        byte[] bits = redisTemplate.execute((RedisCallback<byte[]>) connection ->
            connection.stringCommands().get(key.getBytes(StandardCharsets.UTF_8)));
        Map<LocalDate, Integer> result = new LinkedHashMap<>();
        if (bits == null) {
            return result;
        }
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            int bit = day - 1;
            int byteIndex = bit / 8;
            if (byteIndex < bits.length && (bits[byteIndex] & (1 << (7 - bit % 8))) != 0) {
                result.put(month.atDay(day), 1);
            }
        }
        return result;
    }

    private void replayMonth(long userId, YearMonth month, Map<LocalDate, Integer> monthCounts) {
        String key = ActivityRecordingService.activityKey(bitmapMode, userId, month);
        if (bitmapMode) {
            monthCounts.forEach((date, count) -> {
                if (count > 0) {
                    redisTemplate.opsForValue().setBit(key, date.getDayOfMonth() - 1L, true);
                }
            });
        } else {
            Map<String, String> values = new LinkedHashMap<>();
            monthCounts.forEach((date, count) -> {
                if (count > 0) {
                    values.put(String.valueOf(date.getDayOfMonth()), String.valueOf(count));
                }
            });
            redisTemplate.opsForHash().putAll(key, values);
        }
        ZonedDateTime expiresAt = month.atDay(1).atStartOfDay(clock.getZone()).plusMonths(retentionMonths);
        redisTemplate.expireAt(key, Date.from(expiresAt.toInstant()));
    }

    private Map<LocalDate, Integer> loadArchive(long userId, LocalDate startDate, LocalDate endDate) {
        List<ActivityDailyRow> rows;
        try {
            rows = archiveMapper.selectDailyRange(userId, startDate, endDate);
            if (rows == null || rows.isEmpty()) {
                rows = archiveMapper.selectSubmissionDailyRange(userId, startDate, endDate.plusDays(1));
            }
        } catch (DataAccessException error) {
            log.warn("Activity archive tables are unavailable; reading historical counts from judge_submission: {}",
                error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
            rows = archiveMapper.selectSubmissionDailyRange(userId, startDate, endDate.plusDays(1));
        }
        Map<LocalDate, Integer> result = new HashMap<>();
        for (ActivityDailyRow row : rows) {
            if (row.getActivityDate() != null && row.getActivityCount() > 0) {
                result.put(row.getActivityDate(), row.getActivityCount());
            }
        }
        return result;
    }

    static ActivityHeatmapVO summarize(LocalDate startDate, LocalDate endDate,
                                       Map<LocalDate, Integer> counts) {
        return summarize(startDate, endDate, counts, endDate.getYear(), List.of(endDate.getYear()));
    }

    private static ActivityHeatmapVO summarize(LocalDate startDate, LocalDate endDate,
                                               Map<LocalDate, Integer> counts, int year,
                                               List<Integer> availableYears) {
        int dayCount = Math.toIntExact(endDate.toEpochDay() - startDate.toEpochDay() + 1);
        List<ActivityDay> days = new ArrayList<>(Math.max(1, dayCount));
        int total = 0;
        int activeDays = 0;
        int maxDailyCount = 0;
        int longestStreak = 0;
        int runningStreak = 0;
        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            int count = Math.max(0, counts.getOrDefault(date, 0));
            days.add(new ActivityDay(date, count));
            total += count;
            if (count > 0) {
                activeDays++;
                runningStreak++;
                longestStreak = Math.max(longestStreak, runningStreak);
            } else {
                runningStreak = 0;
            }
            maxDailyCount = Math.max(maxDailyCount, count);
        }

        // A streak remains current throughout the day after its latest activity; today is not a miss yet.
        LocalDate cursor = counts.getOrDefault(endDate, 0) > 0 ? endDate : endDate.minusDays(1);
        int currentStreak = 0;
        while (!cursor.isBefore(startDate) && counts.getOrDefault(cursor, 0) > 0) {
            currentStreak++;
            cursor = cursor.minusDays(1);
        }
        return new ActivityHeatmapVO(startDate, endDate, year, List.copyOf(availableYears), total, activeDays,
            currentStreak, longestStreak, maxDailyCount, List.copyOf(days));
    }
}
