package com.codeleap.problem.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.codeleap.problem.dto.ProblemBatchDeleteResultVO;
import com.codeleap.problem.entity.Problem;

import org.springframework.stereotype.Service;

/** 管理员批量逻辑删除题目；整批在一个事务中删除、退休版本并只压缩一次公开题号。 */
@Service
public class ProblemBatchDeleteService {

    private final ProblemService problemService;

    public ProblemBatchDeleteService(ProblemService problemService) {
        this.problemService = problemService;
    }

    public ProblemBatchDeleteResultVO delete(List<Long> rawIds) {
        List<Long> ids = rawIds.stream()
            .filter(Objects::nonNull)
            .distinct()
            .sorted()
            .toList();
        Map<Long, Problem> deleted = problemService.deleteMany(ids);
        List<ProblemBatchDeleteResultVO.Item> results = new ArrayList<>(ids.size());
        for (Long problemId : ids) {
            Problem problem = deleted.get(problemId);
            if (problem == null) {
                results.add(new ProblemBatchDeleteResultVO.Item(
                    problemId, null, false, "题目不存在或已删除"));
            } else {
                results.add(new ProblemBatchDeleteResultVO.Item(
                    problemId, problem.getTitle(), true, "已删除"));
            }
        }
        int deletedCount = ids.size() - (int) results.stream().filter(item -> !item.success()).count();
        return new ProblemBatchDeleteResultVO(deletedCount, results.size() - deletedCount, List.copyOf(results));
    }
}
