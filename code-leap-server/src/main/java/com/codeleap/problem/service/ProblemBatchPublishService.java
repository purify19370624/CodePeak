package com.codeleap.problem.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.codeleap.common.BizException;
import com.codeleap.problem.dto.ProblemBatchPublishResultVO;
import com.codeleap.problem.dto.ProblemVersionVO;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.problem.version.ProblemVersion;
import com.codeleap.problem.version.ProblemVersionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** 管理员勾选多道未发布题目后，自动验题并发布通过的题目。 */
@Service
public class ProblemBatchPublishService {

    private static final Logger log = LoggerFactory.getLogger(ProblemBatchPublishService.class);
    private static final int MAX_MESSAGE_LENGTH = 500;

    private final ProblemMapper problemMapper;
    private final ProblemVersionService versionService;

    public ProblemBatchPublishService(ProblemMapper problemMapper, ProblemVersionService versionService) {
        this.problemMapper = problemMapper;
        this.versionService = versionService;
    }

    public ProblemBatchPublishResultVO publish(List<Long> rawIds) {
        List<Long> ids = rawIds.stream()
            .filter(Objects::nonNull)
            .distinct()
            .sorted()
            .toList();
        List<ProblemBatchPublishResultVO.Item> results = new ArrayList<>();
        for (Long problemId : ids) {
            results.add(publishOne(problemId));
        }
        int published = (int) results.stream().filter(ProblemBatchPublishResultVO.Item::published).count();
        int skipped = (int) results.stream()
            .filter(item -> item.success() && !item.published())
            .count();
        int failed = results.size() - published - skipped;
        return new ProblemBatchPublishResultVO(published, skipped, failed, List.copyOf(results));
    }

    private ProblemBatchPublishResultVO.Item publishOne(Long problemId) {
        Problem problem = problemMapper.selectOneById(problemId);
        if (problem == null) {
            return failure(problemId, null, "题目不存在");
        }
        String title = problem.getTitle();
        try {
            if (problem.getPublishedVersionId() != null) {
                ProblemVersion currentPublished = versionService.version(problem.getPublishedVersionId());
                if (ProblemVersion.PUBLISHED.equals(currentPublished.getStatus())) {
                    return new ProblemBatchPublishResultVO.Item(
                        problemId, title, true, false, currentPublished.getId(),
                        positive(problem.getProblemNo()), "已发布，无需重复操作");
                }
            }

            ProblemVersionVO candidate = versionService.createCandidate(problemId);
            if (!ProblemVersion.VALIDATION_PASSED.equals(candidate.validationStatus())) {
                return failure(problemId, title, shortMessage(candidate.validationMessage(), "验题未通过"));
            }

            ProblemVersionVO published = versionService.publish(problemId, candidate.id());
            Problem updated = problemMapper.selectOneById(problemId);
            return new ProblemBatchPublishResultVO.Item(
                problemId, title, true, true, published.id(),
                updated == null ? null : positive(updated.getProblemNo()), "验题通过并已发布");
        } catch (BizException e) {
            return failure(problemId, title, e.getMessage());
        } catch (Exception e) {
            log.error("Batch publish failed for problem {}", problemId, e);
            return failure(problemId, title, "发布失败，请稍后重试");
        }
    }

    private static ProblemBatchPublishResultVO.Item failure(Long problemId, String title, String message) {
        return new ProblemBatchPublishResultVO.Item(
            problemId, title, false, false, null, null, shortMessage(message, "发布失败"));
    }

    private static Integer positive(Integer problemNo) {
        return problemNo != null && problemNo > 0 ? problemNo : null;
    }

    private static String shortMessage(String message, String fallback) {
        if (!StringUtils.hasText(message)) {
            return fallback;
        }
        String trimmed = message.strip();
        return trimmed.length() <= MAX_MESSAGE_LENGTH ? trimmed : trimmed.substring(0, MAX_MESSAGE_LENGTH) + "…";
    }
}
