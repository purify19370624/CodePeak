# CodeLeap 判题测试实验集

本目录把所有新增测试脚本集中在同一个文件夹内。它测试三层：

1. **用例质量**：用语义变异体和假阳性程序量化一组用例能否区分错误实现。
2. **判定逻辑**：编译仓库当前的 `JudgeResultHandler`，用合成响应和 go-judge 实机响应检查 AC、WA、TLE、MLE、OLE、RE、CE、SE。
3. **沙箱与资源**：向已经运行的服务器 go-judge 发送文件、进程、网络、环境变量、CPU、内存、时钟和输出洪泛探针。

脚本只调用 `JUDGE_URL` 指向的远端服务，不会启动本地 Docker。

## 文件

| 文件 | 用途 |
| --- | --- |
| `common.py` | go-judge HTTP 客户端、结果提取、Maven/Java 探针构建与报告公共函数 |
| `test_case_quality.py` | 6 个语义变异体、5 个假阳性程序，强弱用例集对照 |
| `test_verdict_matrix.py` | 28 个合成判定场景和必须显式指定服务器地址的实机矩阵 |
| `VerdictPolicyProbe.java` | 直接调用生产类 `JudgeResultHandler`，避免在 Python 里复制判定规则 |
| `test_sandbox.py` | 隔离边界与资源极限探针；主动探针必须传 `--isolated-target-confirmed` |
| `render_report.py` | 将 JSON 证据渲染成 `results/SUMMARY.md` |
| `run-all.ps1` | 依次执行、渲染并汇总退出码 |
| `results/` | 本轮原始 JSON 与摘要；安全探针不保存凭据值或原始敏感输出 |

## 运行

要求 Python 3.8+、JDK 17 和 Maven。Python 脚本只用标准库。服务器端 go-judge 镜像需有 C++ 编译器和 `/bin/sh`，与仓库判题镜像一致。

不连接判题机，只运行用例质量矩阵和合成 verdict 矩阵：

```powershell
.\judge-test-lab\run-all.ps1 -SkipLive
```

测试一个专用的服务器实例：

```powershell
$env:JUDGE_URL = "http://judge.example.internal:5050"
$env:JUDGE_AUTH_TOKEN = "<与服务器一致的随机 Token>"
.\judge-test-lab\run-all.ps1
```

同时运行有界的资源极限探针：

```powershell
.\judge-test-lab\run-all.ps1 -RunResourceProbes
```

也可以单独执行：

```powershell
python .\judge-test-lab\test_case_quality.py
python .\judge-test-lab\test_verdict_matrix.py --url $env:JUDGE_URL --token $env:JUDGE_AUTH_TOKEN
python .\judge-test-lab\test_sandbox.py --url $env:JUDGE_URL --token $env:JUDGE_AUTH_TOKEN `
  --isolated-target-confirmed --run-resource-probes
python .\judge-test-lab\render_report.py
```

资源探针每次只请求 0.3–1.5 秒的运行窗口，并在结束后删除编译产物。网络探针只向 `1.1.1.1:80` 建连后立刻关闭；不会发送数据。仍应只在授权且隔离的判题实例上运行，避免影响共用生产流量。

## 测试口径

### 用例质量

内置的 `distinct-sum` 题库要求输出不同整数之和。变异操作包括重复元素重复计算、32 位溢出、忽略负数、丢弃末元素、返回最大值、空数组崩溃。假阳性程序另含样例查表和“只处理正数”的错误捷径。

“弱”用例集只含互异正整数；“强”用例集增加空数组、重复值、负数、零、32 位溢出、64 位大数和按字符串前缀容易混淆的输入。该题库是方法验证夹具，不读取生产数据库里的题面用例；生产用例应先导出输入/期望输出并复用同样的发布门禁口径。

### Verdict 矩阵

`VerdictPolicyProbe.java` 使用 Maven 构建后的当前 `target/classes`，不维护第二套状态判断。合成矩阵覆盖：

- AC/WA 的空白、CRLF 与行尾空格归一化；
- 实测时间或内存超过限制时，即使输出正确也改判 TLE/MLE；
- 截断输出优先于 TLE、TLE 优先于 MLE 的现行业务优先级；
- `Accepted` 非零退出码、信号、系统调用、未知或缺失状态；
- 编译阶段的 CE 与 SE 边界，以及缺少编译产物。

实机矩阵另行检查普通 AC/WA、CPU TLE、时钟 TLE、MLE、OLE、RE、CE。SE 无法安全诱发，因此使用 `Internal Error` 响应注入验证；结果中会明确标记该证据为合成。

### 沙箱

隔离探针检查 `/etc/passwd` 与符号链接、父进程和判题二进制可见性、宿主敏感变量名、出站 TCP、根目录和 `/judge` 可写性。资源探针检查进程上限、CPU 时间、墙钟时间、内存、stdout 和 stderr。凭据值和主动安全探针的原始输出不落盘。

## 当前结论

本轮报告见 [`results/SUMMARY.md`](results/SUMMARY.md)，机器可读证据见同目录 JSON。

本轮最重要的发现是：服务器 go-judge 的匿名 API 可访问，缺少网络级调用认证；同时 v1.13.3 在 stdout/stderr 超过文件上限时把原始状态报成 `Memory Limit Exceeded`，但字节数确实被截断在 `max + 1`。仓库业务层会先按输出字节超过业务上限判 OLE，因此当前矩阵仍能把该场景判成 OLE，不过这依赖大小复核而不是上游状态契约。

建议按以下顺序改进：

1. 在服务器 go-judge 启动参数启用随机 `-auth-token`，worker 同步配置，并用防火墙只允许 worker 访问 5050。
2. 升级 go-judge，并把 stdout/stderr 洪泛加入升级回归，要求原始状态稳定为 `Output Limit Exceeded`。
3. 把强用例集设为题目发布门禁；关键语义变异体的杀死率从 100% 起步，假阳性程序通过数必须为 0。
4. 把当前 verdict 矩阵和边界值测试加入每次判题机升级的回归清单。
5. 定期对专用测试实例重跑资源探针；生产实例只做只读健康检查。
