package com.codeleap.answer.service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.codeleap.answer.dto.AnswerAccessVO;
import com.codeleap.answer.dto.ReferenceAnswerVO;
import com.codeleap.answer.entity.ProblemAnswer;
import com.codeleap.answer.entity.ProblemReferenceSolution;
import com.codeleap.answer.mapper.ProblemAnswerMapper;
import com.codeleap.answer.mapper.ProblemReferenceSolutionMapper;
import com.codeleap.common.BizException;
import com.codeleap.judge.JudgeSubmission;
import com.codeleap.judge.JudgeSubmissionMapper;
import com.codeleap.learning.LearningService;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.problem.version.ProblemVersion;
import com.codeleap.problem.version.ProblemVersionService;
import com.mybatisflex.core.query.QueryWrapper;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** 参考答案统一入口；解锁条件始终在本服务内查询，不能由前端传入。 */
@Service
public class AnswerService {

    private static final List<String> LANGUAGES = List.of("cpp", "java", "python", "rust", "javascript");

    private final ProblemMapper problemMapper;
    private final ProblemAnswerMapper answerMapper;
    private final ProblemReferenceSolutionMapper solutionMapper;
    private final JudgeSubmissionMapper submissionMapper;
    private final LearningService learningService;
    private final ProblemVersionService versionService;

    public AnswerService(ProblemMapper problemMapper, ProblemAnswerMapper answerMapper,
                         ProblemReferenceSolutionMapper solutionMapper,
                         JudgeSubmissionMapper submissionMapper,
                         LearningService learningService,
                         ProblemVersionService versionService) {
        this.problemMapper = problemMapper;
        this.answerMapper = answerMapper;
        this.solutionMapper = solutionMapper;
        this.submissionMapper = submissionMapper;
        this.learningService = learningService;
        this.versionService = versionService;
    }

    public AnswerAccessVO access(Long userId, Long problemId) {
        return learningService.access(userId, problemId);
    }

    public ReferenceAnswerVO get(Long userId, Long problemId) {
        AnswerAccessVO access = learningService.access(userId, problemId);
        if (!access.unlocked()) {
            throw new BizException(HttpStatus.FORBIDDEN,
                "先完成两次未通过尝试（其中至少一次能够运行）或直接通过本题，再查看完整参考答案");
        }
        ProblemVersion version = versionService.currentPublished(problemId);
        Map<String, String> solutions = versionService.publishedSolutions(version.getId());
        if (solutions.size() != LANGUAGES.size() || LANGUAGES.stream()
            .anyMatch(language -> !StringUtils.hasText(solutions.get(language)))) {
            throw new BizException(HttpStatus.NOT_FOUND, "该版本的参考答案尚未配置完整");
        }
        learningService.recordEvent(userId, problemId, version.getId(), null,
            LearningService.ANSWER_VIEWED, "version=" + version.getId());
        return new ReferenceAnswerVO(problemId, version.getReferenceAnswer(), solutions,
            version.getPublishedAt() == null ? version.getCreateTime() : version.getPublishedAt());
    }

    public ReferenceAnswerVO getForAdmin(Long problemId) {
        requireProblem(problemId);
        return ReferenceAnswerVO.of(problemId, requireAnswer(problemId), requireSolutions(problemId));
    }

    @Transactional
    public void save(Long problemId, String content, Map<String, String> solutions) {
        requireProblem(problemId);
        if (!StringUtils.hasText(content)) {
            throw new BizException("参考答案不能为空");
        }
        Map<String, String> cleanedSolutions = cleanSolutions(solutions);
        LocalDateTime now = LocalDateTime.now();
        ProblemAnswer existing = answerMapper.selectOneById(problemId);
        if (existing == null) {
            ProblemAnswer answer = new ProblemAnswer();
            answer.setProblemId(problemId);
            answer.setReferenceAnswer(content);
            answer.setCreateTime(now);
            answer.setUpdateTime(now);
            answerMapper.insertSelective(answer);
        } else {
            existing.setReferenceAnswer(content);
            existing.setUpdateTime(now);
            answerMapper.update(existing);
        }
        solutionMapper.deleteByQuery(QueryWrapper.create().eq(ProblemReferenceSolution::getProblemId, problemId));
        for (Map.Entry<String, String> entry : cleanedSolutions.entrySet()) {
            ProblemReferenceSolution solution = new ProblemReferenceSolution();
            solution.setProblemId(problemId);
            solution.setLanguage(entry.getKey());
            solution.setCode(entry.getValue());
            solution.setVerified(0);
            solution.setUpdateTime(now);
            solutionMapper.insertSelective(solution);
        }
    }

    private Problem requireProblem(Long problemId) {
        Problem problem = problemId == null ? null : problemMapper.selectOneById(problemId);
        if (problem == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "题目不存在");
        }
        return problem;
    }

    private ProblemAnswer requireAnswer(Long problemId) {
        ProblemAnswer answer = answerMapper.selectOneById(problemId);
        if (answer == null || !StringUtils.hasText(answer.getReferenceAnswer())) {
            throw new BizException(HttpStatus.NOT_FOUND, "该题暂未配置参考答案");
        }
        return answer;
    }

    private Map<String, String> requireSolutions(Long problemId) {
        Map<String, String> found = new LinkedHashMap<>();
        for (ProblemReferenceSolution solution : solutionMapper.selectListByQuery(QueryWrapper.create()
                .eq(ProblemReferenceSolution::getProblemId, problemId)
                .orderBy(ProblemReferenceSolution::getId, true))) {
            found.put(solution.getLanguage(), solution.getCode());
        }
        if (found.size() != LANGUAGES.size() || LANGUAGES.stream().anyMatch(language -> !StringUtils.hasText(found.get(language)))) {
            throw new BizException(HttpStatus.NOT_FOUND, "该题的五语言参考答案尚未配置完整");
        }
        return found;
    }

    private static Map<String, String> cleanSolutions(Map<String, String> solutions) {
        Map<String, String> cleaned = new LinkedHashMap<>();
        for (String language : LANGUAGES) {
            String code = solutions == null ? null : solutions.get(language);
            if (!StringUtils.hasText(code)) {
                throw new BizException("缺少 " + language + " 语言参考答案");
            }
            cleaned.put(language, code);
        }
        return cleaned;
    }
}
