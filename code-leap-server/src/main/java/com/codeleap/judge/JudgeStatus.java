package com.codeleap.judge;

/** 判题状态；PENDING/JUDGING 是进行中，其余都是终态。 */
public enum JudgeStatus {
    PENDING,
    JUDGING,
    AC,
    WA,
    TLE,
    MLE,
    OLE,
    RE,
    CE,
    SE
}
