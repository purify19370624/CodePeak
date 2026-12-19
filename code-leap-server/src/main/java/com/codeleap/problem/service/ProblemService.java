package com.codeleap.problem.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.codeleap.answer.service.AnswerService;
import com.codeleap.common.BizException;
import com.codeleap.common.FlexUpdates;
import com.codeleap.common.PageResult;
import com.codeleap.problem.dto.ProblemDetailVO;
import com.codeleap.problem.dto.ProblemListVO;
import com.codeleap.problem.dto.ProblemSaveRequest;
import com.codeleap.problem.dto.TagSaveRequest;
import com.codeleap.problem.dto.TagVO;
import com.codeleap.problem.dto.TemplateItem;
import com.codeleap.problem.dto.TemplateVO;
import com.codeleap.problem.dto.TestCaseRequest;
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
import com.codeleap.problem.version.ProblemVersion;
import com.codeleap.problem.version.ProblemVersionMapper;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import tools.jackson.core.type.TypeReference;

@Service
public class ProblemService {

    private static final TypeReference<List<KnowledgeTag>> TAG_LIST_TYPE = new TypeReference<>() { };

    /** 与前端 PROBLEM_TYPES 保持一致。 */
    private static final List<String> TYPES = List.of("PROGRAMMING", "CHOICE", "FILL");
    private static final List<String> TEMPLATE_LANGUAGES =
        List.of("cpp", "java", "python", "rust", "javascript");
    private static final int MAX_IMPORT_CASES = 200;

    private final ProblemMapper problemMapper;
    private final ProblemTestCaseMapper testCaseMapper;
    private final ProblemTemplateMapper templateMapper;
    private final KnowledgeTagMapper tagMapper;
    private final ProblemTagMapper problemTagMapper;
    private final ProblemHintMapper hintMapper;
    private final ProblemVersionMapper versionMapper;
    private final AnswerService answerService;
    private final ProblemCatalogCacheService catalogCache;
    private final boolean fullTextEnabled;

    public ProblemService(ProblemMapper problemMapper, ProblemTestCaseMapper testCaseMapper,
                          ProblemTemplateMapper templateMapper, KnowledgeTagMapper tagMapper,
                          ProblemTagMapper problemTagMapper, ProblemHintMapper hintMapper,
                          ProblemVersionMapper versionMapper, AnswerService answerService,
                          ProblemCatalogCacheService catalogCache,
                          @Value("${problem.search.fulltext-enabled:true}") boolean fullTextEnabled) {
        this.problemMapper = problemMapper;
        this.testCaseMapper = testCaseMapper;
        this.templateMapper = templateMapper;
        this.tagMapper = tagMapper;
        this.problemTagMapper = problemTagMapper;
        this.hintMapper = hintMapper;
        this.versionMapper = versionMapper;
        this.answerService = answerService;
        this.catalogCache = catalogCache;
        this.fullTextEnabled = fullTextEnabled;
    }

    public PageResult<ProblemListVO> page(int pageNum, int pageSize, Integer difficulty, Long tagId, String type,
                                          String keyword) {
        int size = Math.min(Math.max(pageSize, 1), 100);
        int current = Math.max(pageNum, 1);
        String requiredType = StringUtils.hasText(type) ? requireType(type) : null;
        String kw = StringUtils.hasText(keyword) ? keyword.trim() : null;
        boolean useFullText = fullTextEnabled && kw != null && kw.codePointCount(0, kw.length()) >= 2;
        QueryWrapper query = QueryWrapper.create()
            .eq(Problem::getDifficulty, difficulty, difficulty != null)
            .eq(Problem::getProblemType, requiredType, requiredType != null);
        if (tagId != null) {
            query.and("EXISTS (SELECT 1 FROM problem_tag pt WHERE pt.problem_id = problem.id AND pt.tag_id = ?)", tagId);
        }
        if (kw != null) {
            if (useFullText) {
                String phrase = "\"" + kw.replace("\\", " ").replace("\"", " ") + "\"";
                query.and("MATCH(title) AGAINST (? IN BOOLEAN MODE)", phrase);
            } else {
                query.like(Problem::getTitle, kw);
            }
        }
        query.orderBy(Problem::getId, false);
        Page<Problem> page = problemMapper.paginate(current, size, query);
        Map<Long, List<TagVO>> tags = tagsByProblemIds(
            page.getRecords().stream().map(Problem::getId).toList());
        return PageResult.of(page, p -> ProblemListVO.of(p, tags.getOrDefault(p.getId(), List.of())));
    }

    public ProblemDetailVO detail(Long id) {
        Problem problem = requireProblem(id);
        List<TemplateVO> templates = templateMapper.selectListByQuery(QueryWrapper.create()
                .eq(ProblemTemplate::getProblemId, id)
                .orderBy(ProblemTemplate::getId, true))
            .stream()
            .map(TemplateVO::of)
            .toList();
        List<TagVO> tags = tagsByProblemIds(List.of(id)).getOrDefault(id, List.of());
        List<String> hints = hintMapper.selectListByQuery(QueryWrapper.create()
                .eq(ProblemHint::getProblemId, id).orderBy(ProblemHint::getHintNo, true))
            .stream().map(ProblemHint::getContent).toList();
        return ProblemDetailVO.of(problem, tags, templates, hints);
    }

    @Transactional
    public Long create(ProblemSaveRequest req) {
        String type = requireType(req.type());
        List<TemplateItem> templates = cleanTemplates(req.templates(), type);
        List<Long> tagIds = existingTagIds(req.tagIds());
        Problem problem = new Problem();
        fill(problem, req, type);
        problem.setProblemNo(problemMapper.nextProblemNo());
        LocalDateTime now = LocalDateTime.now();
        problem.setCreateTime(now);
        problem.setUpdateTime(now);
        problemMapper.insertSelective(problem);
        replaceTags(problem.getId(), tagIds);
        replaceTemplates(problem.getId(), templates);
        replaceHints(problem.getId(), req.hints());
        answerService.save(problem.getId(), req.referenceAnswer(), req.referenceSolutions());
        return problem.getId();
    }

    @Transactional
    public void update(Long id, ProblemSaveRequest req) {
        Problem problem = requireProblem(id);
        String type = requireType(req.type());
        List<TemplateItem> templates = cleanTemplates(req.templates(), type);
        List<Long> tagIds = existingTagIds(req.tagIds());
        fill(problem, req, type);
        problem.setUpdateTime(LocalDateTime.now());
        problemMapper.update(problem, false);
        replaceTags(id, tagIds);
        replaceTemplates(id, templates);
        replaceHints(id, req.hints());
        answerService.save(id, req.referenceAnswer(), req.referenceSolutions());
    }

    /** 逻辑删除工作副本并下架已发布版本；历史快照继续保留供提交记录追溯。 */
    @Transactional
    public void delete(Long id) {
        requireProblem(id);
        problemMapper.deleteById(id);
        ProblemVersion retire = FlexUpdates.entity(ProblemVersion.class, changes -> changes
            .set(ProblemVersion::getStatus, ProblemVersion.RETIRED, true));
        versionMapper.updateByQuery(retire, true, QueryWrapper.create()
            .eq(ProblemVersion::getProblemId, id)
            .eq(ProblemVersion::getStatus, ProblemVersion.PUBLISHED));
        catalogCache.invalidateAfterCommit();
    }

    public List<TestCaseVO> testCases(Long problemId) {
        requireProblem(problemId);
        return testCaseMapper.selectListByQuery(QueryWrapper.create()
                .eq(ProblemTestCase::getProblemId, problemId)
                .orderBy(ProblemTestCase::getId, true))
            .stream()
            .map(TestCaseVO::of)
            .toList();
    }

    public void addTestCase(Long problemId, TestCaseRequest req) {
        requireProblem(problemId);
        insertCase(problemId, req);
    }

    public void updateTestCase(Long problemId, Long caseId, TestCaseRequest req) {
        ProblemTestCase testCase = requireCase(problemId, caseId);
        testCase.setInput(text(req.input()));
        testCase.setOutput(text(req.output()));
        testCaseMapper.update(testCase);
    }

    public void deleteTestCase(Long problemId, Long caseId) {
        requireCase(problemId, caseId);
        testCaseMapper.deleteById(caseId);
    }

    @Transactional
    public int importTestCases(Long problemId, String text) {
        requireProblem(problemId);
        List<TestCaseRequest> cases = parseTestCases(text);
        if (cases.size() > MAX_IMPORT_CASES) {
            throw new BizException("一次最多导入 " + MAX_IMPORT_CASES + " 条用例");
        }
        for (TestCaseRequest testCase : cases) {
            insertCase(problemId, testCase);
        }
        return cases.size();
    }

    public List<KnowledgeTag> tags() {
        return catalogCache.getOrLoad("tags", "all", TAG_LIST_TYPE, () ->
            tagMapper.selectListByQuery(QueryWrapper.create().orderBy(KnowledgeTag::getId, true)));
    }

    public Long createTag(TagSaveRequest req) {
        String name = req.name().trim();
        checkTagName(name, null);
        KnowledgeTag tag = new KnowledgeTag();
        tag.setName(name);
        tag.setDescription(blankToNull(req.description()));
        LocalDateTime now = LocalDateTime.now();
        tag.setCreateTime(now);
        tag.setUpdateTime(now);
        try {
            tagMapper.insertSelective(tag);
        } catch (DuplicateKeyException e) {
            throw new BizException("知识点已存在");
        }
        catalogCache.invalidateAfterCommit();
        return tag.getId();
    }

    public void updateTag(Long id, TagSaveRequest req) {
        requireTag(id);
        String name = req.name().trim();
        checkTagName(name, id);
        try {
            KnowledgeTag update = FlexUpdates.entity(KnowledgeTag.class, changes -> changes
                .set(KnowledgeTag::getName, name, true)
                .set(KnowledgeTag::getDescription, blankToNull(req.description()), true)
                .set(KnowledgeTag::getUpdateTime, LocalDateTime.now(), true));
            tagMapper.updateByQuery(update, true, QueryWrapper.create().eq(KnowledgeTag::getId, id));
        } catch (DuplicateKeyException e) {
            throw new BizException("知识点已存在");
        }
        catalogCache.invalidateAfterCommit();
    }

    @Transactional
    public void deleteTag(Long id) {
        requireTag(id);
        problemTagMapper.deleteByQuery(QueryWrapper.create().eq(ProblemTag::getTagId, id));
        tagMapper.deleteById(id);
        catalogCache.invalidateAfterCommit();
    }

    /** 批量导入文本：用例之间用单独一行 === 分隔，用例内输入和输出之间用单独一行 --- 分隔。 */
    private static List<TestCaseRequest> parseTestCases(String text) {
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        List<TestCaseRequest> cases = new ArrayList<>();
        for (String block : normalized.split("(?m)^===[ \t]*$")) {
            if (!StringUtils.hasText(block)) {
                continue;
            }
            String[] parts = block.split("(?m)^---[ \t]*$", 2);
            if (parts.length < 2) {
                throw new BizException("批量导入格式错误：用例之间用 === 分隔，输入和输出之间用 --- 分隔");
            }
            cases.add(new TestCaseRequest(trimNewlines(parts[0]), trimNewlines(parts[1])));
        }
        if (cases.isEmpty()) {
            throw new BizException("没有可导入的用例");
        }
        return cases;
    }

    /** 只去掉分隔符两侧多出来的换行，保留输入输出里的空格。 */
    private static String trimNewlines(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && value.charAt(start) == '\n') {
            start++;
        }
        while (end > start && value.charAt(end - 1) == '\n') {
            end--;
        }
        return value.substring(start, end);
    }

    private void insertCase(Long problemId, TestCaseRequest req) {
        ProblemTestCase testCase = new ProblemTestCase();
        testCase.setProblemId(problemId);
        testCase.setInput(text(req.input()));
        testCase.setOutput(text(req.output()));
        testCase.setCreateTime(LocalDateTime.now());
        testCaseMapper.insertSelective(testCase);
    }

    /** 一页题目只查询两次关联表，避免按题目逐条查询标签。 */
    private Map<Long, List<TagVO>> tagsByProblemIds(List<Long> problemIds) {
        if (problemIds == null || problemIds.isEmpty()) {
            return Map.of();
        }
        List<ProblemTag> links = problemTagMapper.selectListByQuery(QueryWrapper.create()
            .in(ProblemTag::getProblemId, problemIds)
            .orderBy(ProblemTag::getId, true));
        if (links.isEmpty()) {
            return Map.of();
        }
        List<Long> tagIds = links.stream().map(ProblemTag::getTagId).distinct().toList();
        Map<Long, String> names = tagMapper
            .selectListByQuery(QueryWrapper.create().in(KnowledgeTag::getId, tagIds))
            .stream()
            .collect(Collectors.toMap(KnowledgeTag::getId, KnowledgeTag::getName));
        Map<Long, List<TagVO>> result = new HashMap<>();
        for (ProblemTag link : links) {
            String name = names.get(link.getTagId());
            if (name != null) {
                result.computeIfAbsent(link.getProblemId(), ignored -> new ArrayList<>())
                    .add(new TagVO(link.getTagId(), name));
            }
        }
        return result;
    }

    private List<Long> existingTagIds(List<Long> tagIds) {
        if (tagIds == null || tagIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = tagIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        long found = tagMapper.selectCountByQuery(QueryWrapper.create().in(KnowledgeTag::getId, ids));
        if (found != ids.size()) {
            throw new BizException("知识点标签不存在");
        }
        return ids;
    }

    private void replaceTags(Long problemId, List<Long> tagIds) {
        problemTagMapper.deleteByQuery(QueryWrapper.create().eq(ProblemTag::getProblemId, problemId));
        for (Long tagId : tagIds) {
            ProblemTag link = new ProblemTag();
            link.setProblemId(problemId);
            link.setTagId(tagId);
            link.setCreateTime(LocalDateTime.now());
            problemTagMapper.insertSelective(link);
        }
    }

    private void replaceTemplates(Long problemId, List<TemplateItem> templates) {
        templateMapper.deleteByQuery(QueryWrapper.create().eq(ProblemTemplate::getProblemId, problemId));
        for (TemplateItem item : templates) {
            ProblemTemplate template = new ProblemTemplate();
            template.setProblemId(problemId);
            template.setLanguage(item.language());
            template.setCode(item.code() == null ? "" : item.code());
            template.setUpdateTime(LocalDateTime.now());
            templateMapper.insertSelective(template);
        }
    }

    private void replaceHints(Long problemId, List<String> hints) {
        hintMapper.deleteByQuery(QueryWrapper.create().eq(ProblemHint::getProblemId, problemId));
        List<String> cleaned = cleanHints(hints);
        for (int i = 0; i < cleaned.size(); i++) {
            ProblemHint hint = new ProblemHint();
            hint.setProblemId(problemId);
            hint.setHintNo(i + 1);
            hint.setContent(cleaned.get(i));
            hint.setUpdateTime(LocalDateTime.now());
            hintMapper.insertSelective(hint);
        }
    }

    private static List<String> cleanHints(List<String> hints) {
        if (hints == null) {
            return List.of();
        }
        return hints.stream().filter(StringUtils::hasText).map(String::trim).toList();
    }

    private static List<TemplateItem> cleanTemplates(List<TemplateItem> templates, String type) {
        if (templates == null || templates.isEmpty()) {
            if ("PROGRAMMING".equals(type)) {
                throw new BizException("编程题必须为每种支持的语言提供代码模板，缺少："
                    + String.join("、", TEMPLATE_LANGUAGES));
            }
            return List.of();
        }
        List<TemplateItem> cleaned = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (TemplateItem item : templates) {
            if (item == null || !StringUtils.hasText(item.language())) {
                throw new BizException("代码模板语言不能为空");
            }
            String language = item.language().trim();
            String normalized = language.toLowerCase(Locale.ROOT);
            if (!TEMPLATE_LANGUAGES.contains(normalized)) {
                throw new BizException("不支持的代码模板语言：" + language);
            }
            if (!seen.add(normalized)) {
                throw new BizException("代码模板语言重复：" + language);
            }
            if ("PROGRAMMING".equals(type) && !StringUtils.hasText(item.code())) {
                throw new BizException("代码模板不能为空：" + language);
            }
            cleaned.add(new TemplateItem(normalized, item.code() == null ? "" : item.code()));
        }
        if ("PROGRAMMING".equals(type)) {
            List<String> missing = TEMPLATE_LANGUAGES.stream().filter(language -> !seen.contains(language)).toList();
            if (!missing.isEmpty()) {
                throw new BizException("编程题必须为每种支持的语言提供代码模板，缺少："
                    + String.join("、", missing));
            }
        }
        return cleaned;
    }

    private static void fill(Problem problem, ProblemSaveRequest req, String type) {
        problem.setTitle(req.title().trim());
        problem.setDifficulty(req.difficulty());
        problem.setProblemType(type);
        problem.setDescription(blankToNull(req.description()));
        problem.setInputDesc(blankToNull(req.inputDesc()));
        problem.setOutputDesc(blankToNull(req.outputDesc()));
        problem.setSampleInput(blankToNull(req.sampleInput()));
        problem.setSampleOutput(blankToNull(req.sampleOutput()));
        problem.setTimeComplexity(blankToNull(req.timeComplexity()));
        problem.setSpaceComplexity(blankToNull(req.spaceComplexity()));
        problem.setTimeLimitMs(req.timeLimitMs() == null ? 1000 : req.timeLimitMs());
        problem.setMemoryLimitMb(req.memoryLimitMb() == null ? 256 : req.memoryLimitMb());
    }

    private static String requireType(String type) {
        if (!TYPES.contains(type)) {
            throw new BizException("题型只能是 " + String.join("/", TYPES));
        }
        return type;
    }

    private Problem requireProblem(Long id) {
        Problem problem = id == null ? null : problemMapper.selectOneById(id);
        if (problem == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "题目不存在");
        }
        return problem;
    }

    private ProblemTestCase requireCase(Long problemId, Long caseId) {
        ProblemTestCase testCase = caseId == null ? null : testCaseMapper.selectOneById(caseId);
        if (testCase == null || !testCase.getProblemId().equals(problemId)) {
            throw new BizException(HttpStatus.NOT_FOUND, "测试用例不存在");
        }
        return testCase;
    }

    private KnowledgeTag requireTag(Long id) {
        KnowledgeTag tag = id == null ? null : tagMapper.selectOneById(id);
        if (tag == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "知识点不存在");
        }
        return tag;
    }

    private void checkTagName(String name, Long excludeId) {
        long count = tagMapper.selectCountByQuery(QueryWrapper.create()
            .eq(KnowledgeTag::getName, name)
            .ne(KnowledgeTag::getId, excludeId, excludeId != null));
        if (count > 0) {
            throw new BizException("知识点已存在");
        }
    }

    /** 空格也算空；不做 trim，样例输入里的前导空格要保留。 */
    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value : null;
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
