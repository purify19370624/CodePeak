package com.codeleap.activity;

import java.time.LocalDate;

public class ActivityDailyRow {

    private LocalDate activityDate;
    private int activityCount;

    public LocalDate getActivityDate() {
        return activityDate;
    }

    public void setActivityDate(LocalDate activityDate) {
        this.activityDate = activityDate;
    }

    public int getActivityCount() {
        return activityCount;
    }

    public void setActivityCount(int activityCount) {
        this.activityCount = activityCount;
    }
}
