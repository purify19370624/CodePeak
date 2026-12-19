package com.codeleap.problem.dto;

public class FavoriteFolderItemRow {

    private Long folderId;
    private Long id;
    private Integer problemNo;
    private String title;
    private Integer difficulty;
    private String type;

    public Long getFolderId() {
        return folderId;
    }

    public void setFolderId(Long folderId) {
        this.folderId = folderId;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Integer getProblemNo() {
        return problemNo;
    }

    public void setProblemNo(Integer problemNo) {
        this.problemNo = problemNo;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Integer getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(Integer difficulty) {
        this.difficulty = difficulty;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }
}
