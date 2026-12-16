package com.codeleap.judge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** 设置 JUDGE_URL 后运行，使用真实沙盒验证五种语言的编译与运行。 */
@EnabledIfEnvironmentVariable(named = "JUDGE_URL", matches = ".+")
class RealGoJudgeIntegrationTests {

    private static final Map<JudgeLanguage, String> PROGRAMS = Map.of(
        JudgeLanguage.CPP, """
            #include <iostream>
            int main() { long long a, b; std::cin >> a >> b; std::cout << a + b << '\\n'; }
            """,
        JudgeLanguage.JAVA, """
            import java.util.*;
            public class Main { public static void main(String[] args) {
                Scanner in = new Scanner(System.in); System.out.println(in.nextLong() + in.nextLong());
            }}
            """,
        JudgeLanguage.PYTHON, """
            a, b = map(int, input().split())
            print(a + b)
            """,
        JudgeLanguage.RUST, """
            use std::io::{self, Read};
            fn main() { let mut s=String::new(); io::stdin().read_to_string(&mut s).unwrap();
                let v:Vec<i64>=s.split_whitespace().map(|x|x.parse().unwrap()).collect();
                println!("{}", v[0]+v[1]); }
            """,
        JudgeLanguage.JAVASCRIPT, """
            const fs = require('fs');
            const input = fs.readFileSync(0, 'utf8').trim().split(/\\s+/).map(Number);
            console.log(input[0] + input[1]);
            """);

    @Test
    void allLanguagesCompileAndPassAB() {
        GoJudgeClient client = new GoJudgeClient(System.getenv("JUDGE_URL"));
        JudgeResultHandler handler = new JudgeResultHandler();
        for (JudgeLanguage language : JudgeLanguage.values()) {
            String code = PROGRAMS.get(language);
            GoJudgeClient.Result compile = client.compile(language, code);
            assertEquals("Accepted", compile.status(), language.key() + " 编译失败：" + handler.compileError(compile));
            String fileId = language.artifactName() == null || compile.fileIds() == null
                ? null : compile.fileIds().get(language.artifactName());
            try {
                int timeLimitMs = language.effectiveTimeLimitMs(100);
                int memoryLimitMb = language.effectiveMemoryLimitMb(16);
                List<GoJudgeClient.Result> runs = client.runBatch(language, fileId, code,
                    List.of(new GoJudgeClient.RunSpec("1 2", "3"), new GoJudgeClient.RunSpec("4 5", "9")),
                    timeLimitMs, memoryLimitMb);
                JudgeResultHandler.CaseResult first = handler.judgeCase(runs.get(0), "3", 1,
                    timeLimitMs, memoryLimitMb);
                JudgeResultHandler.CaseResult second = handler.judgeCase(runs.get(1), "9", 2,
                    timeLimitMs, memoryLimitMb);
                assertEquals(JudgeStatus.AC, first.status(), language.key() + "：" + first.message());
                assertEquals(JudgeStatus.AC, second.status(), language.key() + "：" + second.message());
            } finally {
                if (fileId != null) {
                    client.deleteFile(fileId);
                }
            }
        }
    }

    @Test
    void detectsTruncatedInfiniteOutputAsOutputLimit() {
        GoJudgeClient client = new GoJudgeClient(System.getenv("JUDGE_URL"));
        JudgeResultHandler handler = new JudgeResultHandler();
        String code = """
            #include <cstdio>
            int main() { for (;;) std::puts("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"); }
            """;
        GoJudgeClient.Result compile = client.compile(JudgeLanguage.CPP, code);
        assertEquals("Accepted", compile.status());
        String fileId = compile.fileIds().get("main");
        try {
            GoJudgeClient.Result run = client.run(JudgeLanguage.CPP, fileId, code,
                "", 500, 256, "3");
            JudgeResultHandler.CaseResult result = handler.judgeCase(run, "3", 1, 500, 256);
            assertEquals(JudgeStatus.OLE, result.status());
        } finally {
            client.deleteFile(fileId);
        }
    }
}
