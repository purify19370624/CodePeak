package com.codeleap.monitor;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 管理端运行监控摘要；只返回容量与健康数据，不暴露配置值或主机明细。 */
public record RuntimeMonitorOverview(
    Instant checkedAt,
    String status,
    long uptimeSeconds,
    List<Component> components,
    Runtime runtime,
    DatabasePool databasePool,
    Judge judge,
    HttpTraffic http
) {

    public record Component(String key, String name, String status, long latencyMs, String detail) {
    }

    public record Runtime(
        Double processCpuUsagePercent,
        Double systemCpuUsagePercent,
        long heapUsedBytes,
        long heapCommittedBytes,
        Long heapMaxBytes,
        Double heapUsagePercent,
        int liveThreads,
        int daemonThreads,
        int peakThreads,
        int availableProcessors
    ) {
    }

    public record DatabasePool(
        boolean available,
        Integer activeConnections,
        Integer idleConnections,
        Integer totalConnections,
        Integer maxConnections,
        Integer waitingThreads,
        Double usagePercent
    ) {
    }

    public record Judge(
        Integer capacityTotal,
        Integer capacityAvailable,
        Integer activeTasks,
        Integer pendingTasks,
        Double oldestPendingSeconds,
        long admissionAllowed,
        long admissionRejected,
        Map<String, Long> completedByStatus
    ) {
    }

    public record HttpTraffic(long requests, long serverErrors, double averageLatencyMs) {
    }
}
