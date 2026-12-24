package com.codeleap.problem.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.codeleap.common.BizException;
import com.codeleap.problem.dto.FavoriteFolderItemRow;
import com.codeleap.problem.dto.FavoriteFolderSummaryRow;
import com.codeleap.problem.dto.FavoriteFolderVO;
import com.codeleap.problem.dto.FavoriteProblemVO;
import com.codeleap.problem.mapper.ProblemFavoriteMapper;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProblemFavoriteService {

    public static final String DEFAULT_FOLDER = "默认收藏夹";

    private final ProblemFavoriteMapper mapper;

    public ProblemFavoriteService(ProblemFavoriteMapper mapper) {
        this.mapper = mapper;
    }

    public List<FavoriteFolderVO> folders(long userId) {
        List<FavoriteFolderSummaryRow> folderRows = mapper.selectFolders(userId);
        Map<Long, List<FavoriteProblemVO>> itemsByFolder = new LinkedHashMap<>();
        for (FavoriteFolderItemRow item : mapper.selectFolderItems(userId)) {
            itemsByFolder.computeIfAbsent(item.getFolderId(), ignored -> new ArrayList<>())
                .add(new FavoriteProblemVO(item.getId(), item.getProblemNo(), item.getTitle(),
                    item.getDifficulty(), item.getType()));
        }
        return folderRows.stream()
            .map(folder -> {
                List<FavoriteProblemVO> items = List.copyOf(itemsByFolder.getOrDefault(folder.getId(), List.of()));
                return new FavoriteFolderVO(folder.getId(), folder.getName(), items.size(), items);
            })
            .toList();
    }

    @Transactional
    public FavoriteFolderVO createFolder(long userId, String rawName) {
        String name = normalizeName(rawName);
        mapper.insertFolderIgnore(userId, name);
        FavoriteFolderSummaryRow folder = mapper.selectFolderByName(userId, name);
        if (folder == null) {
            throw new BizException(HttpStatus.CONFLICT, "收藏夹创建失败，请重试");
        }
        return new FavoriteFolderVO(folder.getId(), folder.getName(), 0, List.of());
    }

    @Transactional
    public void deleteFolder(long userId, long folderId) {
        FavoriteFolderSummaryRow folder = mapper.selectOwnedFolder(userId, folderId);
        if (folder == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "收藏夹不存在");
        }
        mapper.deleteFolderItems(userId, folderId);
        mapper.deleteFolder(userId, folderId);
    }

    @Transactional
    public void addToFolder(long userId, long folderId, long problemId) {
        if (mapper.countOwnedFolder(userId, folderId) == 0) {
            throw new BizException(HttpStatus.NOT_FOUND, "收藏夹不存在");
        }
        requirePublished(problemId);
        mapper.insertItemIgnore(userId, folderId, problemId);
    }

    public void removeFromFolder(long userId, long folderId, long problemId) {
        mapper.deleteFolderItem(userId, folderId, problemId);
    }

    public List<FavoriteProblemVO> list(long userId) {
        Map<Long, FavoriteProblemVO> unique = new LinkedHashMap<>();
        for (FavoriteFolderVO folder : folders(userId)) {
            for (FavoriteProblemVO problem : folder.problems()) {
                unique.putIfAbsent(problem.id(), problem);
            }
        }
        return List.copyOf(unique.values());
    }

    @Transactional
    public void add(long userId, long problemId) {
        List<FavoriteFolderVO> folders = folders(userId);
        if (folders.isEmpty()) {
            mapper.insertFolderIgnore(userId, DEFAULT_FOLDER);
            folders = folders(userId);
        }
        if (folders.isEmpty()) {
            throw new BizException(HttpStatus.CONFLICT, "默认收藏夹创建失败，请重试");
        }
        addToFolder(userId, folders.get(0).id(), problemId);
    }

    public void remove(long userId, long problemId) {
        mapper.deleteProblemEverywhere(userId, problemId);
    }

    private void requirePublished(long problemId) {
        if (mapper.countPublished(problemId) == 0) {
            throw new BizException(HttpStatus.NOT_FOUND, "题目不存在或尚未发布");
        }
    }

    private String normalizeName(String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            throw new BizException("收藏夹名称不能为空");
        }
        if (name.codePointCount(0, name.length()) > 50) {
            throw new BizException("收藏夹名称不能超过 50 个字符");
        }
        return name;
    }
}
