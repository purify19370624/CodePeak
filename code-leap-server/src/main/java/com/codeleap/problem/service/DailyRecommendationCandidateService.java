package com.codeleap.problem.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.codeleap.problem.dto.DailyProblemRow;
import com.codeleap.problem.dto.DailyProblemTagRow;
import com.codeleap.problem.mapper.DailyRecommendationMapper;

import org.springframework.stereotype.Service;

/** Builds the candidate pool once; tags travel with the pool when it is cached in Redis. */
@Service
public class DailyRecommendationCandidateService {

    private final DailyRecommendationMapper mapper;

    public DailyRecommendationCandidateService(DailyRecommendationMapper mapper) {
        this.mapper = mapper;
    }

    public List<DailyProblemRow> loadPublished() {
        List<DailyProblemRow> candidates = mapper.selectPublishedProblems();
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        Map<Long, List<String>> tagsByProblem = new HashMap<>();
        List<DailyProblemTagRow> tags = mapper.selectPublishedProblemTags();
        if (tags != null) {
            for (DailyProblemTagRow tag : tags) {
                if (tag.getProblemId() != null && tag.getTagName() != null && !tag.getTagName().isBlank()) {
                    tagsByProblem.computeIfAbsent(tag.getProblemId(), ignored -> new ArrayList<>())
                        .add(tag.getTagName());
                }
            }
        }
        for (DailyProblemRow candidate : candidates) {
            candidate.setTags(List.copyOf(tagsByProblem.getOrDefault(candidate.getId(), List.of())));
        }
        return candidates;
    }
}
