package com.codeleap.recommendation;

/** 权重使用 0-1 的小数，三项之和为 1。 */
public record ScoringWeightsVO(double knowledgePoint, double difficulty, double errorType) {
}
