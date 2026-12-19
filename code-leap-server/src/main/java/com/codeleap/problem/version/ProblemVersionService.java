package com.codeleap.problem.version;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import com.codeleap.answer.entity.ProblemAnswer;
import com.codeleap.answer.entity.ProblemReferenceSolution;
import com.codeleap.answer.mapper.ProblemAnswerMapper;
import com.codeleap.answer.mapper.ProblemReferenceSolutionMapper;
import com.codeleap.common.BizException;
import com.codeleap.common.FlexUpdates;
import com.codeleap.common.PageResult;
import com.codeleap.learning.LearningDashboardCacheService;
import com.codeleap.problem.dto.ProblemDetailVO;
import com.codeleap.problem.dto.ProblemListVO;
import com.codeleap.problem.dto.ProblemVersionVO;
import com.codeleap.problem.dto.ProblemVersionValidationVO;
import com.codeleap.problem.dto.TagVO;
import com.codeleap.problem.dto.TemplateVO;
import com.codeleap.problem.dto.TestCaseVO;
import com.codeleap.problem.entity.KnowledgeTag;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.entity.ProblemHint;
import com.codeleap.problem.entity.ProblemTag;
import com.codeleap.problem.entity.ProblemTemplate;
import com.codeleap.problem.entity.ProblemTestCase;
import com.codeleap.problem.mapper.KnowledgeTagMapper;
import com.codeleap.problem.mapper.ProblemHintMapper;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.problem.mapper.ProblemTagMapper;
import com.codeleap.problem.mapper.ProblemTemplateMapper;
import com.codeleap.problem.mapper.ProblemTestCaseMapper;
import com.codeleap.problem.service.ProblemCatalogCacheService;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import tools.jackson.core.type.TypeReference;

/** 工作副本与已发布快照之间的边界；公开读取和判题都只使用已发布版本。 */
@Service
public class ProblemVersionService {

    private static final TypeReference<PageResult<ProblemListVO>> LIST_TYPE = new TypeReference<>() { };
    private static final TypeReference<ProblemDetailVO> DETAIL_TYPE = new TypeReference<>() { };

    private final ProblemMapper problemMapper;
    private final ProblemTestCaseMapper testCaseMapper;
    private final ProblemTemplateMapper templateMapper;
    private final ProblemTagMapper problemTagMapper;
    private final ProblemHintMapper hintMapper;
    private final KnowledgeTagMapper tagMapper;
    private final ProblemAnswerMapper answerMapper;
    private final ProblemReferenceSolutionMapper solutionMapper;
    private final ProblemVersionMapper versionMapper;
    private final ProblemVersionTestCaseMapper versionTestCaseMapper;
    private final ProblemVersionTemplateMapper versionTemplateMapper;
    private final ProblemVersionTagMapper versionTagMapper;
    private final ProblemVersionHintMapper versionHintMapper;
    private final ProblemVersionReferenceSolutionMapper versionSolutionMapper;
    private final ProblemVersionValidationMapper validationMapper;
    private final ProblemPublicationValidator publicationValidator;
    private final ProblemCatalogCacheService catalogCache;
    private final LearningDashboardCacheService dashboardCache;
    private final TransactionTemplate transactionTemplate;
    private final boolean fullTextEnabled;

    public ProblemVersionService(ProblemMapper problemMapper, ProblemTestCaseMapper testCaseMapper,
                                 ProblemTemplateMapper templateMapper, ProblemTagMapper problemTagMapper,
                                 ProblemHintMapper hintMapper, KnowledgeTagMapper tagMapper,
                                 ProblemAnswerMapper answerMapper,
                                 ProblemReferenceSolutionMapper solutionMapper,
                                 ProblemVersionMapper versionMapper,
                                 ProblemVersionTestCaseMapper versionTestCaseMapper,
                                 ProblemVersionTemplateMapper versionTemplateMapper,
                                 ProblemVersionTagMapper versionTagMapper,
                                 ProblemVersionHintMapper versionHintMapper,
                                 ProblemVersionReferenceSolutionMapper versionSolutionMapper,
                                 ProblemVersionValidationMapper validationMapper,
                                 ProblemPublicationValidator publicationValidator,
                                 ProblemCatalogCacheService catalogCache,
                                 LearningDashboardCacheService dashboardCache,
                                 PlatformTransactionManager transactionManager,
                                 @Value("${problem.search.fulltext-enabled:true}") boolean fullTextEnabled) {
        this.problemMapper = problemMapper;
        this.testCaseMapper = testCaseMapper;
        this.templateMapper = templateMapper;
        this.problemTagMapper = problemTagMapper;
        this.hintMapper = hintMapper;
        this.tagMapper = tagMapper;
        this.answerMapper = answerMapper;
        this.solutionMapper = solutionMapper;
        this.versionMapper = versionMapper;
        this.versionTestCaseMapper = versionTestCaseMapper;
        this.versionTemplateMapper = versionTemplateMapper;
        this.versionTagMapper = versionTagMapper;
        this.versionHintMapper = versionHintMapper;
        this.versionSolutionMapper = versionSolutionMapper;
        this.validationMapper = validationMapper;
        this.publicationValidator = publicationValidator;
        this.catalogCache = catalogCache;
        this.dashboardCache = dashboardCache;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.fullTextEnabled = fullTextEnabled;
    }

    public PageResult<ProblemListVO> page(int pageNum, int pageSize, Integer difficulty, Long tagId,
                                          String type, String keyword) {
        int cachedPage = Math.max(pageNum, 1);
        int cachedSize = Math.min(Math.max(pageSize, 1), 100);
        String normalizedType = StringUtils.hasText(type) ? type.trim().toUpperCase() : "";
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : "";
        String signature = cachedPage + "|" + cachedSize + "|" + (difficulty == null ? "" : difficulty)
            + "|" + (tagId == null ? "" : tagId) + "|" + normalizedType + "|" + normalizedKeyword;
        return catalogCache.getOrLoad("list", signature, LIST_TYPE,
            () -> pageUncached(cachedPage, cachedSize, difficulty, tagId, type, keyword));
    }

    private PageResult<ProblemListVO> pageUncached(int pageNum, int pageSize, Integer difficulty, Long tagId,
                                                   String type, String keyword) {
        int size = Math.min(Math.max(pageSize, 1), 100);
        int current = Math.max(pageNum, 1);
        String kw = StringUtils.hasText(keyword) ? keyword.trim() : null;
        QueryWrapper query = QueryWrapper.create()
            .select(ProblemVersion::getId, ProblemVersion::getProblemId, ProblemVersion::getVersionNo,
                ProblemVersion::getTitle, ProblemVersion::getDifficulty, ProblemVersion::getProblemType,
                ProblemVersion::getStatus, ProblemVersion::getPublishedAt, ProblemVersion::getCreateTime)
            .eq(ProblemVersion::getStatus, ProblemVersion.PUBLISHED)
            .eq(ProblemVersion::getDifficulty, difficulty, difficulty != null)
            .eq(ProblemVersion::getProblemType,
                StringUtils.hasText(type) ? type.trim().toUpperCase() : null, StringUtils.hasText(type));
        if (tagId != null) {
            query.and("EXISTS (SELECT 1 FROM problem_version_tag pvt "
                + "WHERE pvt.version_id = problem_version.id AND pvt.tag_id = ?)", tagId);
        }
        if (kw != null) {
            if (fullTextEnabled && kw.codePointCount(0, kw.length()) >= 2) {
                String phrase = "\"" + kw.replace("\\", " ").replace("\"", " ") + "\"";
                query.and("MATCH(title) AGAINST (? IN BOOLEAN MODE)", phrase);
            } else {
                query.like(ProblemVersion::getTitle, kw);
            }
        }
        query.orderBy(ProblemVersion::getProblemId, false);
        Page<ProblemVersion> page = versionMapper.paginate(current, size, query);
        Map<Long, List<TagVO>> tags = tagsByVersionIds(page.getRecords().stream()
            .map(ProblemVersion::getId).toList());
        List<Long> problemIds = page.getRecords().stream().map(ProblemVersion::getProblemId).distinct().toList();
        Map<Long, Integer> problemNumbers = problemIds.isEmpty() ? Map.of()
            : problemMapper.selectListByIds(problemIds).stream()
                .filter(problem -> problem.getProblemNo() != null)
                .collect(Collectors.toMap(Problem::getId, Problem::getProblemNo));
        return PageResult.of(page, p -> ProblemListVO.of(p, problemNumbers.get(p.getProblemId()),
            tags.getOrDefault(p.getId(), List.of())));
    }

    public ProblemDetailVO detail(Long problemId) {
        return catalogCache.getOrLoad("detail", String.valueOf(problemId), DETAIL_TYPE, () -> {
            ProblemVersion version = currentPublishedSlim(problemId);
            return detailOf(version);
        });
    }

    public ProblemVersion currentPublished(Long problemId) {
        Problem problem = requirePublishedProblem(problemId);
        ProblemVersion version = versionMapper.selectOneById(problem.getPublishedVersionId());
        if (version == null || !ProblemVersion.PUBLISHED.equals(version.getStatus())) {
            throw new BizException(HttpStatus.NOT_FOUND, "题目尚未发布");
        }
        return version;
    }

    /** 列表、学习状态和判题入口不需要加载参考答案等大字段。 */
    public ProblemVersion currentPublishedSlim(Long problemId) {
        Problem problem = requirePublishedProblem(problemId);
        ProblemVersion version = versionMapper.selectOneByQuery(slimVersionQuery()
            .eq(ProblemVersion::getId, problem.getPublishedVersionId()));
        if (version == null || !ProblemVersion.PUBLISHED.equals(version.getStatus())) {
            throw new BizException(HttpStatus.NOT_FOUND, "题目尚未发布");
        }
        return version;
    }

    public ProblemVersion findPublished(Long problemId) {
        try {
            return currentPublishedSlim(problemId);
        } catch (BizException e) {
            return null;
        }
    }

    public ProblemVersion version(Long versionId) {
        ProblemVersion version = versionId == null ? null : versionMapper.selectOneById(versionId);
        if (version == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "题目版本不存在");
        }
        return version;
    }

    public List<TestCaseVO> testCases(Long problemId) {
        ProblemVersion version = currentPublishedSlim(problemId);
        return versionTestCaseMapper.selectListByQuery(QueryWrapper.create()
                .eq(ProblemVersionTestCase::getVersionId, version.getId())
                .orderBy(ProblemVersionTestCase::getCaseNo, true))
            .stream()
            .map(c -> new TestCaseVO(c.getId(), c.getInput(), c.getOutput()))
            .toList();
    }

    public List<ProblemVersionTestCase> versionTestCases(Long versionId) {
        return versionTestCaseMapper.selectListByQuery(QueryWrapper.create()
            .eq(ProblemVersionTestCase::getVersionId, versionId)
            .orderBy(ProblemVersionTestCase::getCaseNo, true));
    }

    public long versionTestCaseCount(Long versionId) {
        return versionTestCaseMapper.selectCountByQuery(QueryWrapper.create()
            .eq(ProblemVersionTestCase::getVersionId, versionId));
    }

    public List<ProblemVersionHint> versionHints(Long versionId) {
        return versionHintMapper.selectListByQuery(QueryWrapper.create()
            .eq(ProblemVersionHint::getVersionId, versionId)
            .orderBy(ProblemVersionHint::getHintNo, true));
    }

    public List<TagVO> versionTags(Long versionId) {
        return versionTagMapper.selectListByQuery(QueryWrapper.create()
                .eq(ProblemVersionTag::getVersionId, versionId)
                .orderBy(ProblemVersionTag::getTagId, true))
            .stream()
            .map(tag -> new TagVO(tag.getTagId(), tag.getTagName()))
            .toList();
    }

    public List<ProblemVersionTag> versionTagRows(Long versionId) {
        return versionTagMapper.selectListByQuery(QueryWrapper.create()
            .eq(ProblemVersionTag::getVersionId, versionId)
            .orderBy(ProblemVersionTag::getTagId, true));
    }

    public Map<String, String> publishedSolutions(Long versionId) {
        Map<String, String> result = new LinkedHashMap<>();
        for (ProblemVersionReferenceSolution solution : versionSolutionMapper.selectListByQuery(
            QueryWrapper.create().eq(ProblemVersionReferenceSolution::getVersionId, versionId)
                .orderBy(ProblemVersionReferenceSolution::getId, true))) {
            result.put(solution.getLanguage(), solution.getCode());
        }
        return result;
    }

    /** 创建不可变候选快照并同步验题；验题失败也保留结果供管理员查看。 */
    public ProblemVersionVO createCandidate(Long problemId) {
        ProblemVersion version = transactionTemplate.execute(status -> snapshot(problemId));
        if (version == null) {
            throw new BizException("创建题目版本失败");
        }
        publicationValidator.validate(version.getId());
        return versionVO(version(version.getId()));
    }

    @Transactional
    public ProblemVersionVO publish(Long problemId, Long versionId) {
        Problem problem = problemMapper.selectOneById(problemId);
        if (problem == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "题目不存在");
        }
        ProblemVersion target = version(versionId);
        if (!Objects.equals(target.getProblemId(), problemId)) {
            throw new BizException(HttpStatus.NOT_FOUND, "题目版本不存在");
        }
        if (!ProblemVersion.IN_REVIEW.equals(target.getStatus())
            || !ProblemVersion.VALIDATION_PASSED.equals(target.getValidationStatus())) {
            throw new BizException("该版本尚未通过发布验题");
        }
        ProblemVersion retire = FlexUpdates.entity(ProblemVersion.class, changes -> changes
            .set(ProblemVersion::getStatus, ProblemVersion.RETIRED, true));
        versionMapper.updateByQuery(retire, true, QueryWrapper.create()
            .eq(ProblemVersion::getProblemId, problemId)
            .eq(ProblemVersion::getStatus, ProblemVersion.PUBLISHED));
        LocalDateTime now = LocalDateTime.now();
        ProblemVersion published = FlexUpdates.entity(ProblemVersion.class, changes -> changes
            .set(ProblemVersion::getStatus, ProblemVersion.PUBLISHED, true)
            .set(ProblemVersion::getPublishedAt, now, true));
        versionMapper.updateByQuery(published, true, QueryWrapper.create()
            .eq(ProblemVersion::getId, versionId));
        Problem working = FlexUpdates.entity(Problem.class, changes -> changes
            .set(Problem::getPublishedVersionId, versionId, true));
        problemMapper.updateByQuery(working, true, QueryWrapper.create().eq(Problem::getId, problemId));
        catalogCache.invalidateAfterCommit();
        dashboardCache.invalidateCatalogAfterCommit();
        return versionVO(version(versionId));
    }

    public List<ProblemVersionVO> versions(Long problemId) {
        if (problemMapper.selectOneById(problemId) == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "题目不存在");
        }
        return versionMapper.selectListByQuery(QueryWrapper.create()
                .eq(ProblemVersion::getProblemId, problemId)
                .orderBy(ProblemVersion::getVersionNo, false))
            .stream().map(this::versionVO).toList();
    }

    public List<ProblemVersionValidationVO> validations(Long versionId) {
        return validationMapper.selectListByQuery(QueryWrapper.create()
                .eq(ProblemVersionValidation::getVersionId, versionId)
                .orderBy(ProblemVersionValidation::getId, true))
            .stream()
            .map(v -> new ProblemVersionValidationVO(v.getLanguage(), v.getStatus(), v.getPassedCases(),
                v.getTotalCases(), v.getTimeUsedMs(), v.getMessage()))
            .toList();
    }

    private ProblemVersion snapshot(Long problemId) {
        Problem problem = problemMapper.selectOneById(problemId);
        if (problem == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "题目不存在");
        }
        ProblemAnswer answer = answerMapper.selectOneById(problemId);
        if (answer == null || !StringUtils.hasText(answer.getReferenceAnswer())) {
            throw new BizException("请先填写参考答案");
        }
        List<ProblemTestCase> cases = testCaseMapper.selectListByQuery(QueryWrapper.create()
            .eq(ProblemTestCase::getProblemId, problemId).orderBy(ProblemTestCase::getId, true));
        List<ProblemVersion> existing = versionMapper.selectListByQuery(QueryWrapper.create()
            .eq(ProblemVersion::getProblemId, problemId)
            .orderBy(ProblemVersion::getVersionNo, false).limit(1));
        int versionNo = existing.isEmpty() ? 1 : existing.get(0).getVersionNo() + 1;
        ProblemVersion version = new ProblemVersion();
        version.setProblemId(problemId);
        version.setVersionNo(versionNo);
        version.setStatus(ProblemVersion.IN_REVIEW);
        version.setTitle(problem.getTitle());
        version.setDifficulty(problem.getDifficulty());
        version.setProblemType(problem.getProblemType());
        version.setDescription(problem.getDescription());
        version.setInputDesc(problem.getInputDesc());
        version.setOutputDesc(problem.getOutputDesc());
        version.setSampleInput(problem.getSampleInput());
        version.setSampleOutput(problem.getSampleOutput());
        version.setTimeComplexity(problem.getTimeComplexity());
        version.setSpaceComplexity(problem.getSpaceComplexity());
        version.setTimeLimitMs(problem.getTimeLimitMs());
        version.setMemoryLimitMb(problem.getMemoryLimitMb());
        version.setReferenceAnswer(answer.getReferenceAnswer());
        version.setValidationStatus(ProblemVersion.VALIDATION_PENDING);
        version.setValidationMessage("正在验证五语言参考解");
        version.setCreateTime(LocalDateTime.now());
        versionMapper.insertSelective(version);

        int caseNo = 1;
        for (ProblemTestCase item : cases) {
            ProblemVersionTestCase row = new ProblemVersionTestCase();
            row.setVersionId(version.getId());
            row.setCaseNo(caseNo++);
            row.setInput(item.getInput());
            row.setOutput(item.getOutput());
            versionTestCaseMapper.insertSelective(row);
        }
        for (ProblemTemplate item : templateMapper.selectListByQuery(QueryWrapper.create()
            .eq(ProblemTemplate::getProblemId, problemId).orderBy(ProblemTemplate::getId, true))) {
            ProblemVersionTemplate row = new ProblemVersionTemplate();
            row.setVersionId(version.getId());
            row.setLanguage(item.getLanguage());
            row.setCode(item.getCode());
            versionTemplateMapper.insertSelective(row);
        }
        for (ProblemHint item : hintMapper.selectListByQuery(QueryWrapper.create()
            .eq(ProblemHint::getProblemId, problemId).orderBy(ProblemHint::getHintNo, true))) {
            ProblemVersionHint row = new ProblemVersionHint();
            row.setVersionId(version.getId());
            row.setHintNo(item.getHintNo());
            row.setContent(item.getContent());
            versionHintMapper.insertSelective(row);
        }
        Map<Long, String> tagNames = tagMapper.selectListByQuery(QueryWrapper.create()
                .in(KnowledgeTag::getId, workingTagIds(problemId)))
            .stream().collect(Collectors.toMap(KnowledgeTag::getId, KnowledgeTag::getName));
        for (ProblemTag item : problemTagMapper.selectListByQuery(QueryWrapper.create()
            .eq(ProblemTag::getProblemId, problemId).orderBy(ProblemTag::getId, true))) {
            String name = tagNames.get(item.getTagId());
            if (name == null) {
                continue;
            }
            ProblemVersionTag row = new ProblemVersionTag();
            row.setVersionId(version.getId());
            row.setTagId(item.getTagId());
            row.setTagName(name);
            versionTagMapper.insertSelective(row);
        }
        for (ProblemReferenceSolution item : solutionMapper.selectListByQuery(QueryWrapper.create()
            .eq(ProblemReferenceSolution::getProblemId, problemId)
            .orderBy(ProblemReferenceSolution::getId, true))) {
            ProblemVersionReferenceSolution row = new ProblemVersionReferenceSolution();
            row.setVersionId(version.getId());
            row.setLanguage(item.getLanguage());
            row.setCode(item.getCode());
            versionSolutionMapper.insertSelective(row);
        }
        return version;
    }

    private List<Long> workingTagIds(Long problemId) {
        List<Long> ids = problemTagMapper.selectListByQuery(QueryWrapper.create()
                .eq(ProblemTag::getProblemId, problemId))
            .stream().map(ProblemTag::getTagId).distinct().toList();
        return ids.isEmpty() ? List.of(-1L) : ids;
    }

    private ProblemDetailVO detailOf(ProblemVersion version) {
        List<TemplateVO> templates = versionTemplateMapper.selectListByQuery(QueryWrapper.create()
                .eq(ProblemVersionTemplate::getVersionId, version.getId())
                .orderBy(ProblemVersionTemplate::getId, true))
            .stream().map(t -> new TemplateVO(t.getId(), t.getLanguage(),
                t.getCode())).toList();
        // 提示必须经 LearningService 按有效尝试逐步开放，公开详情不能把完整提示一次带出。
        Problem problem = problemMapper.selectOneById(version.getProblemId());
        return ProblemDetailVO.of(version, problem == null ? null : problem.getProblemNo(),
            versionTags(version.getId()), templates, List.of());
    }

    private Problem requirePublishedProblem(Long problemId) {
        Problem problem = problemId == null ? null : problemMapper.selectOneById(problemId);
        if (problem == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "题目不存在");
        }
        if (problem.getPublishedVersionId() == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "题目尚未发布");
        }
        return problem;
    }

    private static QueryWrapper slimVersionQuery() {
        return QueryWrapper.create().select(
            ProblemVersion::getId, ProblemVersion::getProblemId, ProblemVersion::getVersionNo,
            ProblemVersion::getTitle, ProblemVersion::getDifficulty, ProblemVersion::getProblemType,
            ProblemVersion::getDescription, ProblemVersion::getInputDesc, ProblemVersion::getOutputDesc,
            ProblemVersion::getSampleInput, ProblemVersion::getSampleOutput,
            ProblemVersion::getTimeComplexity, ProblemVersion::getSpaceComplexity,
            ProblemVersion::getTimeLimitMs, ProblemVersion::getMemoryLimitMb,
            ProblemVersion::getStatus, ProblemVersion::getCreateTime, ProblemVersion::getPublishedAt);
    }

    private ProblemVersionVO versionVO(ProblemVersion version) {
        return new ProblemVersionVO(version.getId(), version.getProblemId(), version.getVersionNo(),
            version.getStatus(), version.getValidationStatus(), version.getValidationMessage(),
            version.getCreateTime(), version.getPublishedAt(), validations(version.getId()));
    }

    private Map<Long, List<TagVO>> tagsByVersionIds(List<Long> versionIds) {
        if (versionIds == null || versionIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<TagVO>> result = new HashMap<>();
        for (ProblemVersionTag row : versionTagMapper.selectListByQuery(QueryWrapper.create()
            .in(ProblemVersionTag::getVersionId, versionIds)
            .orderBy(ProblemVersionTag::getTagId, true))) {
            result.computeIfAbsent(row.getVersionId(), ignored -> new ArrayList<>())
                .add(new TagVO(row.getTagId(), row.getTagName()));
        }
        return result;
    }
}
