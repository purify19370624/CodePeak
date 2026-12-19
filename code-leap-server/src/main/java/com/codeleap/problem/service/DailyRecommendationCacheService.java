package com.codeleap.problem.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import com.codeleap.problem.dto.DailyProblemRow;
import com.codeleap.problem.dto.DailyRecommendationConfig;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class DailyRecommendationCacheService {

    private static final Logger log = LoggerFactory.getLogger(DailyRecommendationCacheService.class);
    private static final DateTimeFormatter KEY_DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private static final TypeReference<List<DailyProblemRow>> CANDIDATE_LIST = new TypeReference<>() { };

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final boolean redisEnabled;
    private final Duration ttl;

    public DailyRecommendationCacheService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            @Value("${problem.daily-recommend.redis-enabled:true}") boolean redisEnabled,
            @Value("${problem.daily-recommend.cache-ttl:25h}") Duration ttl) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.redisEnabled = redisEnabled;
        this.ttl = ttl;
    }

    public void write(LocalDate date, DailyRecommendationConfig config, List<DailyProblemRow> candidates) {
        if (!redisEnabled) {
            return;
        }
        redisTemplate.opsForValue().set(configKey(date), objectMapper.writeValueAsString(config), ttl);
        redisTemplate.opsForValue().set(candidateKey(date), objectMapper.writeValueAsString(candidates), ttl);
    }

    public CacheSnapshot read(LocalDate date) {
        if (!redisEnabled) {
            return null;
        }
        try {
            String configJson = redisTemplate.opsForValue().get(configKey(date));
            String candidatesJson = redisTemplate.opsForValue().get(candidateKey(date));
            if (configJson == null || candidatesJson == null) {
                return null;
            }
            DailyRecommendationConfig config = objectMapper.readValue(configJson, DailyRecommendationConfig.class);
            List<DailyProblemRow> candidates = objectMapper.readValue(candidatesJson, CANDIDATE_LIST);
            if (!date.equals(config.configDate())) {
                return null;
            }
            return new CacheSnapshot(config, candidates);
        } catch (DataAccessException error) {
            log.warn("Daily recommendation cache is unavailable; falling back to MySQL: {}",
                error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
            return null;
        } catch (RuntimeException error) {
            log.warn("Daily recommendation cache contains invalid data; falling back to MySQL: {}",
                error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
            return null;
        }
    }

    static String configKey(LocalDate date) {
        return "codeleap:daily-recommend:" + KEY_DATE.format(date) + ":config";
    }

    static String candidateKey(LocalDate date) {
        return "codeleap:daily-recommend:" + KEY_DATE.format(date) + ":candidates";
    }

    public record CacheSnapshot(DailyRecommendationConfig config, List<DailyProblemRow> candidates) {
    }
}
