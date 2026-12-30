package com.codeleap.problem.service;

import java.util.ArrayList;
import java.util.List;

import com.codeleap.learning.LearningDashboardCacheService;
import com.codeleap.problem.mapper.ProblemNumberAssignment;
import com.codeleap.problem.mapper.ProblemMapper;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 已发布题号始终按当前发布顺序连续排列。
 * 调用方和版本发布都先锁 problem_number_sequence，再用同一顺序锁题目，避免并发空洞与死锁。
 */
@Service
public class ProblemNumberCompactionService {

    private final ProblemMapper problemMapper;
    private final ProblemCatalogCacheService catalogCache;
    private final LearningDashboardCacheService dashboardCache;

    public ProblemNumberCompactionService(ProblemMapper problemMapper,
                                          ProblemCatalogCacheService catalogCache,
                                          LearningDashboardCacheService dashboardCache) {
        this.problemMapper = problemMapper;
        this.catalogCache = catalogCache;
        this.dashboardCache = dashboardCache;
    }

    @Transactional
    public int compact() {
        Long sequence = problemMapper.lockProblemNumberSequence();
        if (sequence == null) {
            throw new IllegalStateException("题号序列尚未初始化");
        }
        int nextNegative = problemMapper.minNegativeProblemNo() - 1;
        List<Long> publishedIds = problemMapper.publishedProblemIdsForNumbering();
        List<Long> nonPublishedPositiveIds = problemMapper.nonPublishedProblemIdsWithNonNegativeNumbers();

        // 所有需要换号的题目一次搬到更低的负号区，避开唯一索引并保持每个临时题号唯一。
        List<ProblemNumberAssignment> temporary = new ArrayList<>(
            publishedIds.size() + nonPublishedPositiveIds.size());
        for (Long id : nonPublishedPositiveIds) {
            temporary.add(new ProblemNumberAssignment(id, nextNegative--));
        }
        for (Long id : publishedIds) {
            temporary.add(new ProblemNumberAssignment(id, nextNegative--));
        }
        if (!temporary.isEmpty()) {
            problemMapper.batchUpdateProblemNumbers(temporary);
        }

        // 已发布题按现有顺序一次批量压成 1..N。
        List<ProblemNumberAssignment> compacted = new ArrayList<>(publishedIds.size());
        int nextNumber = 1;
        for (Long id : publishedIds) {
            compacted.add(new ProblemNumberAssignment(id, nextNumber++));
        }
        if (!compacted.isEmpty()) {
            problemMapper.batchUpdateProblemNumbers(compacted);
        }
        problemMapper.setProblemNumberSequence(nextNumber);
        catalogCache.invalidateAfterCommit();
        dashboardCache.invalidateCatalogAfterCommit();
        return temporary.size() + compacted.size();
    }
}
