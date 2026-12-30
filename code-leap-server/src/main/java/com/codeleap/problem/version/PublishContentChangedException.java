package com.codeleap.problem.version;

/** 排队后工作副本已改变，原发布任务不能再固定新内容为候选快照。 */
public class PublishContentChangedException extends RuntimeException {
    public PublishContentChangedException() {
        super("题目内容已修改");
    }
}
