package com.codeleap.problem.controller;

import java.util.List;

import com.codeleap.common.ApiResponse;
import com.codeleap.common.PageResult;
import com.codeleap.problem.dto.ProblemDetailVO;
import com.codeleap.problem.dto.ProblemListVO;
import com.codeleap.problem.dto.TestCaseVO;
import com.codeleap.problem.dto.DailyProblemVO;
import com.codeleap.problem.dto.FavoriteProblemVO;
import com.codeleap.problem.dto.FavoriteFolderVO;
import com.codeleap.problem.dto.CreateFavoriteFolderRequest;
import com.codeleap.problem.entity.KnowledgeTag;
import com.codeleap.problem.service.ProblemService;
import com.codeleap.problem.service.DailyProblemService;
import com.codeleap.problem.service.ProblemFavoriteService;
import com.codeleap.problem.version.ProblemVersionService;

import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 题库读接口，登录后的用户都能访问。 */
@RestController
@RequestMapping("/problem")
public class ProblemController {

    private final ProblemService problemService;
    private final ProblemVersionService versionService;
    private final DailyProblemService dailyProblemService;
    private final ProblemFavoriteService favoriteService;

    public ProblemController(ProblemService problemService, ProblemVersionService versionService,
                             DailyProblemService dailyProblemService, ProblemFavoriteService favoriteService) {
        this.problemService = problemService;
        this.versionService = versionService;
        this.dailyProblemService = dailyProblemService;
        this.favoriteService = favoriteService;
    }

    @GetMapping("/list")
    public ApiResponse<PageResult<ProblemListVO>> list(@RequestParam(defaultValue = "1") int pageNum,
                                                 @RequestParam(defaultValue = "10") int pageSize,
                                                 @RequestParam(required = false) Integer difficulty,
                                                 @RequestParam(required = false) Long tagId,
                                                 @RequestParam(required = false) String type,
                                                 @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(versionService.page(pageNum, pageSize, difficulty, tagId, type, keyword));
    }

    @GetMapping("/tags")
    public ApiResponse<List<KnowledgeTag>> tags() {
        return ApiResponse.ok(problemService.tags());
    }

    @GetMapping("/daily")
    public ApiResponse<DailyProblemVO> daily() {
        return ApiResponse.ok(dailyProblemService.daily());
    }

    @GetMapping("/favorites")
    public ApiResponse<List<FavoriteProblemVO>> favorites(Authentication authentication) {
        return ApiResponse.ok(favoriteService.list((Long) authentication.getPrincipal()));
    }

    @GetMapping("/favorite-folders")
    public ApiResponse<List<FavoriteFolderVO>> favoriteFolders(Authentication authentication) {
        return ApiResponse.ok(favoriteService.folders((Long) authentication.getPrincipal()));
    }

    @PostMapping("/favorite-folders")
    public ApiResponse<FavoriteFolderVO> createFavoriteFolder(
            Authentication authentication,
            @Valid @RequestBody CreateFavoriteFolderRequest request) {
        return ApiResponse.ok(favoriteService.createFolder(
            (Long) authentication.getPrincipal(), request.name()));
    }

    @DeleteMapping("/favorite-folders/{folderId}")
    public ApiResponse<Boolean> deleteFavoriteFolder(Authentication authentication,
                                                     @PathVariable Long folderId) {
        favoriteService.deleteFolder((Long) authentication.getPrincipal(), folderId);
        return ApiResponse.ok(true);
    }

    @PostMapping("/favorite-folders/{folderId}/problems/{problemId}")
    public ApiResponse<Boolean> addToFavoriteFolder(Authentication authentication,
                                                    @PathVariable Long folderId,
                                                    @PathVariable Long problemId) {
        favoriteService.addToFolder((Long) authentication.getPrincipal(), folderId, problemId);
        return ApiResponse.ok(true);
    }

    @DeleteMapping("/favorite-folders/{folderId}/problems/{problemId}")
    public ApiResponse<Boolean> removeFromFavoriteFolder(Authentication authentication,
                                                         @PathVariable Long folderId,
                                                         @PathVariable Long problemId) {
        favoriteService.removeFromFolder((Long) authentication.getPrincipal(), folderId, problemId);
        return ApiResponse.ok(false);
    }

    @PostMapping("/{id}/favorite")
    public ApiResponse<Boolean> favorite(Authentication authentication, @PathVariable Long id) {
        favoriteService.add((Long) authentication.getPrincipal(), id);
        return ApiResponse.ok(true);
    }

    @DeleteMapping("/{id}/favorite")
    public ApiResponse<Boolean> unfavorite(Authentication authentication, @PathVariable Long id) {
        favoriteService.remove((Long) authentication.getPrincipal(), id);
        return ApiResponse.ok(false);
    }

    @GetMapping("/{id}")
    public ApiResponse<ProblemDetailVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(versionService.detail(id));
    }

    @GetMapping("/{id}/test-cases")
    public ApiResponse<List<TestCaseVO>> testCases(@PathVariable Long id) {
        return ApiResponse.ok(versionService.testCases(id));
    }
}
