package com.codeleap.learning;

/** Database aggregate counts; historical rows are not loaded into the JVM. */
public class LearningDashboardStats {

    private long totalStudied;
    private long mastered;
    private long needsReview;
    private long learning;

    public long getTotalStudied() {
        return totalStudied;
    }

    public void setTotalStudied(long totalStudied) {
        this.totalStudied = totalStudied;
    }

    public long getMastered() {
        return mastered;
    }

    public void setMastered(long mastered) {
        this.mastered = mastered;
    }

    public long getNeedsReview() {
        return needsReview;
    }

    public void setNeedsReview(long needsReview) {
        this.needsReview = needsReview;
    }

    public long getLearning() {
        return learning;
    }

    public void setLearning(long learning) {
        this.learning = learning;
    }
}
