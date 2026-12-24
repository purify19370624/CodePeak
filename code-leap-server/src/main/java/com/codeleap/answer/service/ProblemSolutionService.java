package com.codeleap.answer.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.codeleap.answer.dto.ProblemSolutionCreateRequest;
import com.codeleap.answer.dto.ProblemSolutionDetailVO;
import com.codeleap.answer.dto.ProblemSolutionSummaryVO;
import com.codeleap.answer.dto.SolutionInteractionStatsVO;
import com.codeleap.answer.dto.SolutionLikeVO;
import com.codeleap.answer.entity.ProblemSolutionPost;
import com.codeleap.answer.mapper.ProblemSolutionInteractionMapper;
import com.codeleap.answer.mapper.ProblemSolutionPostMapper;
import com.codeleap.common.BizException;
import com.codeleap.common.PageResult;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.user.entity.SysUser;
import com.codeleap.user.mapper.SysUserMapper;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** 用户题解的发布、列表和详情读取。 */
@Service
public class ProblemSolutionService {

    private static final Set<String> LANGUAGES = Set.of("cpp", "java", "python", "rust", "javascript");
    private static final int EXCERPT_LENGTH = 140;

    private final ProblemSolutionPostMapper solutionMapper;
    private final ProblemMapper problemMapper;
    private final SysUserMapper userMapper;
    private final ProblemSolutionInteractionMapper interactionMapper;
    private final Clock clock;

    public ProblemSolutionService(ProblemSolutionPostMapper solutionMapper, ProblemMapper problemMapper,
                                  SysUserMapper userMapper, ProblemSolutionInteractionMapper interactionMapper,
                                  Clock clock) {
        this.solutionMapper = solutionMapper;
        this.problemMapper = problemMapper;
        this.userMapper = userMapper;
        this.interactionMapper = interactionMapper;
        this.clock = clock;
    }

    public PageResult<ProblemSolutionSummaryVO> list(Long userId, Long problemId, int pageNum, int pageSize,
                                                     String keyword, String rawLanguage, String sort) {
        requireProblem(problemId);
        int size = Math.min(Math.max(pageSize, 1), 20);
        int current = Math.max(pageNum, 1);
        QueryWrapper query = QueryWrapper.create().eq(ProblemSolutionPost::getProblemId, problemId);
        if (StringUtils.hasText(keyword)) {
            String pattern = "%" + keyword.trim() + "%";
            query.and("(title LIKE ? OR content LIKE ?)", pattern, pattern);
        }
        if (StringUtils.hasText(rawLanguage)) {
            query.eq(ProblemSolutionPost::getLanguage, normalizeLanguage(rawLanguage));
        }
        boolean oldestFirst = "oldest".equalsIgnoreCase(sort);
        query.orderBy(ProblemSolutionPost::getCreateTime, oldestFirst)
            .orderBy(ProblemSolutionPost::getId, oldestFirst);
        Page<ProblemSolutionPost> page = solutionMapper.paginate(current, size, query);
        List<Long> authorIds = page.getRecords().stream()
            .map(ProblemSolutionPost::getUserId)
            .distinct()
            .toList();
        Map<Long, SysUser> authors = authorIds.isEmpty() ? Map.of()
            : userMapper.selectListByIds(authorIds).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity()));
        return new PageResult<>(
            page.getRecords().stream()
                .map(post -> toSummary(post, authors.get(post.getUserId()), userId))
                .toList(),
            page.getTotalRow(), page.getPageSize(), page.getPageNumber(), page.getTotalPage());
    }

    @Transactional
    public ProblemSolutionDetailVO get(Long userId, Long solutionId) {
        ProblemSolutionPost post = solutionId == null ? null : solutionMapper.selectOneById(solutionId);
        if (post == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "题解不存在或已删除");
        }
        if (userId != null && !post.getUserId().equals(userId)) {
            interactionMapper.insertView(solutionId, userId, LocalDateTime.now(clock));
        }
        return toDetail(post, userMapper.selectOneById(post.getUserId()), userId);
    }

    @Transactional
    public SolutionLikeVO toggleLike(Long userId, Long solutionId) {
        ProblemSolutionPost post = solutionId == null ? null : solutionMapper.selectOneById(solutionId);
        if (post == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "题解不存在或已删除");
        }
        boolean liked = interactionMapper.countUserLike(solutionId, userId) > 0;
        if (liked) interactionMapper.deleteLike(solutionId, userId);
        else interactionMapper.insertLike(solutionId, userId, LocalDateTime.now(clock));
        return new SolutionLikeVO(!liked, interactionMapper.countLikes(solutionId));
    }

    public SolutionInteractionStatsVO stats(Long userId) {
        LocalDate today = LocalDate.now(clock);
        LocalDateTime start = today.minusDays(1).atStartOfDay(clock.getZone()).toLocalDateTime();
        LocalDateTime end = today.atStartOfDay(clock.getZone()).toLocalDateTime();
        return new SolutionInteractionStatsVO(
            interactionMapper.countAuthorViews(userId),
            interactionMapper.countAuthorViewsBetween(userId, start, end),
            interactionMapper.countAuthorLikes(userId),
            interactionMapper.countAuthorLikesBetween(userId, start, end));
    }

    @Transactional
    public ProblemSolutionDetailVO create(Long userId, Long problemId, ProblemSolutionCreateRequest request) {
        requireProblem(problemId);
        SysUser author = userId == null ? null : userMapper.selectOneById(userId);
        if (author == null || !author.isEnabled()) {
            throw new BizException(HttpStatus.UNAUTHORIZED, "当前用户不可发布题解");
        }
        String title = request.title().trim();
        String content = request.content().trim();
        String language = normalizeLanguage(request.language());
        String code = trimToNull(request.code());
        LocalDateTime now = LocalDateTime.now(clock);

        ProblemSolutionPost post = new ProblemSolutionPost();
        post.setProblemId(problemId);
        post.setUserId(userId);
        post.setTitle(title);
        post.setContent(content);
        post.setLanguage(language);
        post.setCode(code);
        post.setCreateTime(now);
        post.setUpdateTime(now);
        post.setDeleted(0);
        solutionMapper.insertSelective(post);
        return toDetail(post, author, userId);
    }

    private ProblemSolutionSummaryVO toSummary(ProblemSolutionPost post, SysUser author, Long currentUserId) {
        return new ProblemSolutionSummaryVO(
            post.getId(), post.getProblemId(), post.getTitle(), excerpt(post.getContent()),
            post.getLanguage(), StringUtils.hasText(post.getCode()), post.getUserId(),
            authorName(author), author == null ? null : author.getAvatar(), post.getCreateTime(),
            post.getUserId().equals(currentUserId),
            interactionMapper.countViews(post.getId()), interactionMapper.countLikes(post.getId()),
            currentUserId != null && interactionMapper.countUserLike(post.getId(), currentUserId) > 0);
    }

    private ProblemSolutionDetailVO toDetail(ProblemSolutionPost post, SysUser author, Long currentUserId) {
        return new ProblemSolutionDetailVO(
            post.getId(), post.getProblemId(), post.getTitle(), post.getContent(), post.getLanguage(),
            post.getCode(), post.getUserId(), authorName(author), author == null ? null : author.getAvatar(),
            post.getCreateTime(), post.getUpdateTime(), post.getUserId().equals(currentUserId),
            interactionMapper.countViews(post.getId()), interactionMapper.countLikes(post.getId()),
            currentUserId != null && interactionMapper.countUserLike(post.getId(), currentUserId) > 0);
    }

    private Problem requireProblem(Long problemId) {
        Problem problem = problemId == null ? null : problemMapper.selectOneById(problemId);
        if (problem == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "题目不存在或尚未发布");
        }
        return problem;
    }

    private static String normalizeLanguage(String rawLanguage) {
        String language = rawLanguage == null ? "" : rawLanguage.trim().toLowerCase();
        if (!LANGUAGES.contains(language)) {
            throw new BizException("不支持该编程语言");
        }
        return language;
    }

    private static String trimToNull(String value) {
        if (!StringUtils.hasText(value)) return null;
        return value.trim();
    }

    private static String excerpt(String content) {
        String normalized = content == null ? "" : content.replaceAll("\\s+", " ").trim();
        if (normalized.codePointCount(0, normalized.length()) <= EXCERPT_LENGTH) return normalized;
        int end = normalized.offsetByCodePoints(0, EXCERPT_LENGTH);
        return normalized.substring(0, end) + "…";
    }

    private static String authorName(SysUser author) {
        if (author == null) return "已注销用户";
        if (StringUtils.hasText(author.getNickname())) return author.getNickname();
        return StringUtils.hasText(author.getUsername()) ? author.getUsername() : "匿名用户";
    }
}
