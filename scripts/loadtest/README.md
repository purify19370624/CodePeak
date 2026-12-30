# HTTP 并发压测

`http-load.js` 使用 k6 以固定数量虚拟用户持续请求。默认先用 `10s` 从 0 加到 `1000` 并发，再稳定保持 `30s`，最后用 `5s` 退出；只发送 GET 请求，不创建题目、提交判题或修改用户数据。

## 场景

| `SCENARIO` | 请求 | 是否需要令牌 | 用途 |
| --- | --- | --- | --- |
| `health` | `GET /api/health/live` | 否 | 测量 Tomcat、Spring MVC 和响应链路的基础吞吐上限 |
| `list` | `GET /api/problem/list?pageNum=1&pageSize=20` | 普通用户令牌 | 测题库列表读取 |
| `tags` | `GET /api/problem/tags` | 普通用户令牌 | 测知识点标签读取 |
| `read` | 列表与标签按 2:1 轮询 | 普通用户令牌 | 测混合只读流量 |

`health` 不访问 MySQL、Redis 或 go-judge，所以它的 QPS 不能当作题库读取或判题提交 QPS。认证接口会经过 JWT 会话校验，并根据接口访问数据库或缓存。

## 运行

在仓库根目录执行，PowerShell 示例：

```powershell
$env:API_BASE_URL = 'http://127.0.0.1:8080'
$env:SCENARIO = 'health'
$env:VUS = '1000'
$env:RAMP_UP = '10s'
$env:DURATION = '30s'

k6 run --summary-export .\loadtest-summary.json .\scripts\loadtest\http-load.js
```

测业务读取时，把一个专用普通用户的短期访问令牌放到进程环境变量，不要把令牌写在脚本或提交到仓库：

```powershell
$env:SCENARIO = 'read'
$env:API_TOKEN = '<短期访问令牌>'
k6 run --summary-export .\read-summary.json .\scripts\loadtest\http-load.js
```

脚本在正式计时前请求一次目标接口；地址错误、令牌无效或服务不可用时立即停止。运行中错误比例超过 `MAX_ERROR_RATE`（默认 `0.2`）并持续 5 秒时会自动熔断，避免服务失联后继续制造没有意义的连接。

## 结果解释

- `steady_requests_total.count / 稳定持续时间（秒）`：1000 并发保持阶段的总 QPS，这是主要容量结果。
- `steady_successful_requests_total.count / 稳定持续时间（秒）`：只统计 HTTP 200 的有效业务 QPS。
- `steady_success_duration`：稳定阶段成功请求的延迟分布，重点看 `p(95)` 和 `p(99)`。
- `http_reqs.rate`：包含升压和退出阶段在内的整场测试平均吞吐，不要把它当作稳定并发 QPS。
- `http_req_failed`：非预期状态码或网络错误的比例。鉴权失败、超时和连接错误都不能算有效业务容量。
- `vus_max`：k6 实际分配的最大并发虚拟用户数。

脚本默认只在错误比例超过 20% 并持续 5 秒时熔断，不按响应延迟判定通过或失败，便于先记录当前容量基线。压测机与后端在同一台机器时，k6 和服务端会争用 CPU、网络和磁盘；结果适合比较同一环境下的版本或配置变化，不能直接当作生产集群容量。

## 2026-12-30 本机基线

使用 `health` 场景在本机回环地址测得，压测机和后端共用一台 16 逻辑处理器、约 16 GB 内存的 Windows 机器。正式压测前先用 20 并发做了 2 秒稳定阶段冒烟，随后运行默认的 10 秒升压、30 秒稳定、5 秒退出。

| 指标 | 结果 |
| --- | ---: |
| 目标并发 | 1000 VU |
| 全流程完成请求 | 842,093 |
| 错误请求 | 0 |
| 稳定阶段 30 秒完成请求 | 554,465 |
| 稳定阶段总 QPS | 18,482.17 |
| 稳定阶段成功 QPS | 18,482.17 |
| 稳定阶段平均响应 | 34.53 ms |
| 稳定阶段 p95 / p99 | 74.31 ms / 108.71 ms |
| 稳定阶段最大响应 | 247.78 ms |

这组数据只代表未登录、无数据库和 Redis 访问的 `GET /api/health/live` 在本机的吞吐上限。它不能代表题库列表、登录校验或判题提交的 QPS，也不能用于推断两个判题名额能处理多少并发提交。详细说明见 [2026-12-30-local-health-1000.md](results/2026-12-30-local-health-1000.md)。

## 1000 个不同用户各提交一次

`judge-submit-load.js` 用于真实调用 `POST /api/judge/submit`。每个虚拟用户读取一个不同令牌，只提交一次，模拟 1000 个不同用户各提交一次。默认在 `10s` 内均匀分散到达，可通过 `ARRIVAL_WINDOW` 调整；设为 `0s` 才是瞬间同时到达。脚本默认拒绝非本机地址；压测独立的远程环境时需要显式设置 `ALLOW_NON_LOCAL=true`。

运行前必须准备：

- 与正式数据隔离的 MySQL、Redis、go-judge 和后端；
- `TOKENS_FILE`：仅包含 1000 个不同启用用户访问令牌的 JSON 字符串数组，文件放在仓库外；
- `PROBLEM_ID`：该隔离库中可用于压测的已发布编程题；
- `SUBMIT_CODE_FILE` 和 `LANGUAGE`：有代表性的代码，语言取 `cpp`、`java`、`python`、`rust` 或 `javascript`。

第一阶段只看提交入口的受理突发：

```powershell
$env:API_BASE_URL = 'http://127.0.0.1:8080'
$env:TOKENS_FILE = 'C:\temp\judge-load-tokens.json'
$env:PROBLEM_ID = '123'
$env:LANGUAGE = 'python'
$env:SUBMIT_CODE_FILE = 'C:\temp\judge-load-solution.py'
$env:WAIT_FOR_COMPLETION = 'false'

k6 run --summary-export .\judge-submit-summary.json .\scripts\loadtest\judge-submit-load.js
```

第二阶段要等待终态，应在重置后的同一隔离环境中运行，并设置 `WAIT_FOR_COMPLETION=true`。脚本会通过带鉴权的 `/api/judge/{id}/wait` 长轮询，直到终态或 `MAX_WAIT`（默认 10 分钟）：

| 指标 | 含义 |
| --- | --- |
| `submit_accepted_total.count` | 获得准入并写入数据库的提交数 |
| `submit_queue_full_total.count` | 因全局队列已满返回 `429` 的提交数 |
| `submit_server_error_total.count` | 网络错误或 HTTP 5xx 数量；数据库连接池超时属于这一类 |
| `submit_rejected_total.count` | 次数限制、活动任务限制、参数或鉴权等非服务端错误的拒绝数 |
| `submit_accepted_duration` | 被受理请求的响应延迟 |
| `judge_completed_total.count` | 在等待期限内进入 AC/WA/TLE/MLE/OLE/RE/CE/SE 终态的提交数 |
| `judge_end_to_end_duration` | 从提交获得到进入终态的端到端延迟 |
| `judge_completed_total.rate` | 本次整场测试的平均终态完成吞吐，可近似作为完成 QPS |
| `judge_completion_timeouts_total.count` | 在 `MAX_WAIT` 内没有进入终态的数量 |

`judge_end_to_end_duration` 和 `judge_completed_total` 用来回答“实际每秒完成多少份判题”；受理请求的响应 QPS 高，不代表这些提交已完成判题。1000 人各提交一次的一次性突发没有持续到达率，应同时报告受理数、拒绝数、完成数和端到端延迟，不能只报一个 QPS。

## 判题吞吐的限制

真实 `POST /api/judge/submit` 是异步写入：接口返回只表示提交已受理，不表示判题完成。即使每个用户只提交一次，也会先触发全局队列准入。当前默认单用户每分钟最多 10 次、最多同时有 3 个等待或判题任务，全局等待队列默认 200；正在执行的任务不占这 200 个等待名额，执行名额另由并发配置决定。队列满后返回 `429`。空队列面对 1000 个不同用户几乎同时各提交一次时，一次很短的突发通常约 200 个获准进入等待；如果调度器在突发期间已经把任务取走执行，还能再受理约等于执行名额的数量，例如本机配置 2 时理论瞬时上限约为 202 个，其余请求会收到 `429`。压测应同时记录以下指标：

- 提交接口的成功受理 QPS、`429` 比例与响应延迟；
- 等待队列长度、最久等待时间和容量占用；
- 从受理到 AC/WA 等终态的端到端延迟；
- 超时、系统错误、判题机 CPU 与内存；
- 测试提交和临时账号的清理结果。

不要对共享开发库或正式环境直接发送 1000 个真实提交。
