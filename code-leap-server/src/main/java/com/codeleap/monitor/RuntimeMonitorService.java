package com.codeleap.monitor;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.lang.management.ThreadMXBean;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;

import com.codeleap.config.ServiceHealthProbe;
import com.codeleap.judge.JudgeStatus;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Service;

/** 汇总现有探针与 Micrometer 指标，供管理员在一个请求内查看运行状态。 */
@Service
public class RuntimeMonitorService {

    private static final double WARNING_PERCENT = 90.0;
    private static final double POOL_WARNING_PERCENT = 95.0;

    private final ServiceHealthProbe healthProbe;
    private final DataSource dataSource;
    private final MeterRegistry meterRegistry;

    public RuntimeMonitorService(ServiceHealthProbe healthProbe, DataSource dataSource,
                                 MeterRegistry meterRegistry) {
        this.healthProbe = healthProbe;
        this.dataSource = dataSource;
        this.meterRegistry = meterRegistry;
    }

    public RuntimeMonitorOverview overview() {
        ServiceHealthProbe.Snapshot snapshot = healthProbe.probe();
        RuntimeMonitorOverview.Runtime runtime = runtime();
        RuntimeMonitorOverview.DatabasePool databasePool = databasePool();
        RuntimeMonitorOverview.Judge judge = judge();
        RuntimeMonitorOverview.HttpTraffic http = httpTraffic();
        List<RuntimeMonitorOverview.Component> components = components(snapshot);
        boolean down = components.stream().anyMatch(component -> "DOWN".equals(component.status()));
        boolean warning = !snapshot.judgeAuthConfigured()
            || above(runtime.processCpuUsagePercent(), WARNING_PERCENT)
            || above(runtime.heapUsagePercent(), WARNING_PERCENT)
            || above(databasePool.usagePercent(), POOL_WARNING_PERCENT)
            || positive(databasePool.waitingThreads());
        String status = down ? "DOWN" : (warning ? "WARNING" : "HEALTHY");
        return new RuntimeMonitorOverview(
            Instant.now(), status, ManagementFactory.getRuntimeMXBean().getUptime() / 1000,
            components, runtime, databasePool, judge, http
        );
    }

    private List<RuntimeMonitorOverview.Component> components(ServiceHealthProbe.Snapshot snapshot) {
        List<RuntimeMonitorOverview.Component> components = new ArrayList<>();
        components.add(new RuntimeMonitorOverview.Component(
            "backend", "后端服务", "UP", 0, "API 进程可正常响应"
        ));
        for (ServiceHealthProbe.Check check : snapshot.checks()) {
            components.add(new RuntimeMonitorOverview.Component(
                check.key(), componentName(check.key()), check.status(), check.latencyMs(), check.detail()
            ));
        }
        return components;
    }

    private String componentName(String key) {
        return switch (key) {
            case "database" -> "MySQL";
            case "redis" -> "Redis";
            case "judge" -> "go-judge";
            default -> key;
        };
    }

    private RuntimeMonitorOverview.Runtime runtime() {
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        long used = Math.max(0, heap.getUsed());
        long committed = Math.max(0, heap.getCommitted());
        Long max = heap.getMax() > 0 ? heap.getMax() : null;
        Double heapPercent = max == null ? null : round(used * 100.0 / max, 1);
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        java.lang.management.OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
        Double processCpu = null;
        Double systemCpu = null;
        if (os instanceof com.sun.management.OperatingSystemMXBean extended) {
            processCpu = percent(extended.getProcessCpuLoad());
            systemCpu = percent(extended.getCpuLoad());
        }
        return new RuntimeMonitorOverview.Runtime(
            processCpu, systemCpu, used, committed, max, heapPercent,
            threads.getThreadCount(), threads.getDaemonThreadCount(), threads.getPeakThreadCount(),
            os.getAvailableProcessors()
        );
    }

    private RuntimeMonitorOverview.DatabasePool databasePool() {
        try {
            HikariDataSource hikari = dataSource.unwrap(HikariDataSource.class);
            HikariPoolMXBean pool = hikari.getHikariPoolMXBean();
            if (pool == null) {
                return unavailablePool();
            }
            int active = pool.getActiveConnections();
            int max = hikari.getMaximumPoolSize();
            double usage = max <= 0 ? 0 : round(active * 100.0 / max, 1);
            return new RuntimeMonitorOverview.DatabasePool(
                true, active, pool.getIdleConnections(), pool.getTotalConnections(), max,
                pool.getThreadsAwaitingConnection(), usage
            );
        } catch (Exception ignored) {
            return unavailablePool();
        }
    }

    private RuntimeMonitorOverview.DatabasePool unavailablePool() {
        return new RuntimeMonitorOverview.DatabasePool(false, null, null, null, null, null, null);
    }

    private RuntimeMonitorOverview.Judge judge() {
        Map<String, Long> completed = new LinkedHashMap<>();
        for (JudgeStatus status : JudgeStatus.values()) {
            if (status != JudgeStatus.PENDING && status != JudgeStatus.JUDGING) {
                completed.put(status.name(), 0L);
            }
        }
        for (Counter counter : meterRegistry.find("judge.submissions.completed").counters()) {
            String status = counter.getId().getTag("status");
            if (status != null) {
                completed.merge(status, Math.round(counter.count()), Long::sum);
            }
        }
        return new RuntimeMonitorOverview.Judge(
            integerGauge("judge.capacity.total"), integerGauge("judge.capacity.available"),
            integerGauge("judge.tasks.active"), integerGauge("judge.queue.pending"),
            gauge("judge.queue.oldest.pending.seconds"),
            Math.round(counterCount("judge.admission.allowed")),
            Math.round(counterCount("judge.admission.rejected")), completed
        );
    }

    private RuntimeMonitorOverview.HttpTraffic httpTraffic() {
        double requests = 0;
        double errors = 0;
        double totalSeconds = 0;
        for (Meter meter : meterRegistry.getMeters()) {
            if (!"http.server.requests".equals(meter.getId().getName()) || !(meter instanceof Timer timer)) {
                continue;
            }
            double count = timer.count();
            requests += count;
            totalSeconds += timer.totalTime(TimeUnit.SECONDS);
            String status = timer.getId().getTag("status");
            String outcome = timer.getId().getTag("outcome");
            if ((status != null && status.startsWith("5")) || "SERVER_ERROR".equals(outcome)) {
                errors += count;
            }
        }
        double averageMs = requests == 0 ? 0 : round(totalSeconds * 1000 / requests, 1);
        return new RuntimeMonitorOverview.HttpTraffic(Math.round(requests), Math.round(errors), averageMs);
    }

    private Double gauge(String name) {
        Gauge gauge = meterRegistry.find(name).gauge();
        if (gauge == null || !Double.isFinite(gauge.value())) {
            return null;
        }
        return round(gauge.value(), 2);
    }

    private Integer integerGauge(String name) {
        Double value = gauge(name);
        return value == null ? null : Math.max(0, value.intValue());
    }

    private double counterCount(String name) {
        double total = 0;
        for (Counter counter : meterRegistry.find(name).counters()) {
            total += counter.count();
        }
        return total;
    }

    private Double percent(double load) {
        return load < 0 || !Double.isFinite(load) ? null : round(Math.min(100, load * 100), 1);
    }

    private boolean above(Double value, double threshold) {
        return value != null && value >= threshold;
    }

    private boolean positive(Integer value) {
        return value != null && value > 0;
    }

    private double round(double value, int digits) {
        double scale = Math.pow(10, digits);
        return Math.round(value * scale) / scale;
    }
}
