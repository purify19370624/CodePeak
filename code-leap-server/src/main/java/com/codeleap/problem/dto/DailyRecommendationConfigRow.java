package com.codeleap.problem.dto;

import java.time.LocalDate;

public class DailyRecommendationConfigRow {

    private LocalDate configDate;
    private Integer limitN;
    private Long yesterdaySubmissions;
    private String algorithmMode;
    private Integer previousLimitN;
    private LocalDate sourceDate;
    private Integer candidateCount;

    public LocalDate getConfigDate() {
        return configDate;
    }

    public void setConfigDate(LocalDate configDate) {
        this.configDate = configDate;
    }

    public Integer getLimitN() {
        return limitN;
    }

    public void setLimitN(Integer limitN) {
        this.limitN = limitN;
    }

    public Long getYesterdaySubmissions() {
        return yesterdaySubmissions;
    }

    public void setYesterdaySubmissions(Long yesterdaySubmissions) {
        this.yesterdaySubmissions = yesterdaySubmissions;
    }

    public String getAlgorithmMode() {
        return algorithmMode;
    }

    public void setAlgorithmMode(String algorithmMode) {
        this.algorithmMode = algorithmMode;
    }

    public Integer getPreviousLimitN() {
        return previousLimitN;
    }

    public void setPreviousLimitN(Integer previousLimitN) {
        this.previousLimitN = previousLimitN;
    }

    public LocalDate getSourceDate() {
        return sourceDate;
    }

    public void setSourceDate(LocalDate sourceDate) {
        this.sourceDate = sourceDate;
    }

    public Integer getCandidateCount() {
        return candidateCount;
    }

    public void setCandidateCount(Integer candidateCount) {
        this.candidateCount = candidateCount;
    }
}
