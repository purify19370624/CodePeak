package com.codeleap.judge;

import java.util.List;
import java.util.Locale;

import com.codeleap.common.BizException;

/**
 * 五种语言的编译/运行配置。命令是可信配置，用户只能选择 key。
 * 非 C/C++ 的时间和内存按参考项目放大 2 倍，抵消解释器/JVM 启动开销。
 */
public enum JudgeLanguage {
    CPP("cpp", "main.cpp", "main", 1, 1, 10_000, 20_000, 512,
        List.of("/usr/bin/g++", "-std=c++17", "-O2", "-pipe", "-o", "main", "main.cpp")),
    JAVA("java", "Main.java", "Main.jar", 2, 2, 20_000, 30_000, 512, List.of()),
    PYTHON("python", "main.py", null, 2, 2, 5_000, 10_000, 256,
        List.of("/usr/bin/python3", "-m", "py_compile", "main.py")),
    RUST("rust", "main.rs", "main", 2, 2, 20_000, 30_000, 512,
        List.of("/usr/bin/rustc", "-O", "main.rs", "-o", "main")),
    JAVASCRIPT("javascript", "main.js", null, 2, 2, 5_000, 10_000, 256,
        List.of("/usr/bin/node", "--check", "main.js"));

    private final String key;
    private final String sourceName;
    private final String artifactName;
    private final int timeMultiplier;
    private final int memoryMultiplier;
    private final int compileCpuMs;
    private final int compileClockMs;
    private final int compileMemoryMb;
    private final List<String> compileArgs;

    // shortcut: Debian 镜像的 JDK 把 security 配置放在 /etc，而 go-judge 沙盒不挂载 /etc。
    // 用 /w/jhome 软链绕过；换成 JDK 自带 conf/security 的镜像后可删除，相关 copyIn 在 GoJudgeClient。
    private static final String JAVA_SETUP =
        "JDK=$(dirname \"$(dirname \"$(readlink -f /usr/bin/javac)\")\"); "
            + "for n in bin lib jmods include legal man release; do ln -sfn \"$JDK/$n\" /w/jhome/$n; done; ";

    JudgeLanguage(String key, String sourceName, String artifactName, int timeMultiplier, int memoryMultiplier,
                  int compileCpuMs, int compileClockMs, int compileMemoryMb, List<String> compileArgs) {
        this.key = key;
        this.sourceName = sourceName;
        this.artifactName = artifactName;
        this.timeMultiplier = timeMultiplier;
        this.memoryMultiplier = memoryMultiplier;
        this.compileCpuMs = compileCpuMs;
        this.compileClockMs = compileClockMs;
        this.compileMemoryMb = compileMemoryMb;
        this.compileArgs = compileArgs;
    }

    public static JudgeLanguage fromKey(String key) {
        String normalized = key == null ? "" : key.trim().toLowerCase(Locale.ROOT);
        for (JudgeLanguage language : values()) {
            if (language.key.equals(normalized)) {
                return language;
            }
        }
        throw new BizException("不支持的语言：" + key);
    }

    public String key() {
        return key;
    }

    public String sourceName() {
        return sourceName;
    }

    /** 编译产物文件名；Python/Node 只做语法检查，没有产物。 */
    public String artifactName() {
        return artifactName;
    }

    public int timeMultiplier() {
        return timeMultiplier;
    }

    public int memoryMultiplier() {
        return memoryMultiplier;
    }

    /** 语言最低启动开销兜底，避免极低题面限制把正常启动误判成 TLE/MLE。 */
    public int effectiveTimeLimitMs(int problemTimeLimitMs) {
        int multiplied = Math.max(1, problemTimeLimitMs) * timeMultiplier;
        int minimum = switch (this) {
            case CPP -> 100;
            case JAVA -> 1_000;
            case PYTHON -> 300;
            case RUST -> 200;
            case JAVASCRIPT -> 500;
        };
        return Math.max(multiplied, minimum);
    }

    public int effectiveMemoryLimitMb(int problemMemoryLimitMb) {
        int multiplied = Math.max(1, problemMemoryLimitMb) * memoryMultiplier;
        int minimum = switch (this) {
            case CPP -> 16;
            case JAVA -> 128;
            case PYTHON -> 32;
            case RUST -> 32;
            case JAVASCRIPT -> 64;
        };
        return Math.max(multiplied, minimum);
    }

    public int compileCpuMs() {
        return compileCpuMs;
    }

    public int compileClockMs() {
        return compileClockMs;
    }

    public int compileMemoryMb() {
        return compileMemoryMb;
    }

    public List<String> compileArgs() {
        if (this == JAVA) {
            return List.of("/bin/sh", "-c", JAVA_SETUP
                + "/usr/bin/javac -J-Djava.home=/w/jhome -J-Djava.io.tmpdir=/w -encoding UTF-8 Main.java"
                + " && /usr/bin/jar -J-Djava.home=/w/jhome -J-Djava.io.tmpdir=/w cf Main.jar *.class");
        }
        return compileArgs;
    }

    /** 后端自动拼接测试入口时使用的代码分隔标记。 */
    public String harnessMarker() {
        return switch (this) {
            case PYTHON -> "# __CODELEAP_HARNESS_START__";
            case RUST -> "// __CODELEAP_HARNESS_START__";
            case CPP, JAVA, JAVASCRIPT -> "/* __CODELEAP_HARNESS_START__ */";
        };
    }

    public List<String> runArgs(int memoryMb) {
        return switch (this) {
            case CPP, RUST -> List.of("/w/" + artifactName);
            case JAVA -> List.of("/bin/sh", "-c", JAVA_SETUP + "exec /usr/bin/java -Dfile.encoding=UTF-8"
                + " -Djava.home=/w/jhome -Djava.io.tmpdir=/w -XX:+UseSerialGC -XX:ActiveProcessorCount=1"
                + " -Xmx" + heapMb(memoryMb) + "m -cp /w/" + artifactName + " Main");
            case PYTHON -> List.of("/usr/bin/python3", "/w/" + sourceName);
            case JAVASCRIPT -> List.of("/usr/bin/node", "--max-old-space-size=" + heapMb(memoryMb),
                "/w/" + sourceName);
        };
    }

    private static int heapMb(int memoryMb) {
        return Math.max(16, memoryMb * 3 / 5);
    }
}
