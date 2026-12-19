# CodeLeap 性能优化方案

## 仪表盘缓存、Redis 原子准入与判题 Worker 拆分

本文对应压力测试后确定的第 1、3、5 项优化：

1. 为学习仪表盘增加 Redis 缓存。
2. 将提交频率、单用户活动任务数和全局等待队列判断改为 Redis 原子准入。
3. 将 Web API 与判题 worker 拆分为独立部署单元。

本次不引入 RabbitMQ 或 Kafka。当前任务仍以 MySQL 为最终事实来源，Redis 用于读缓存和准入控制。后续队列吞吐不足时，再评估 Redis Streams 或 RabbitMQ。

## 1. 背景与目标

当前压力测试环境是单台开发机上的一个 Spring Boot 实例，连接远程 MySQL、Redis 和 go-judge。最高 200 VU 的结果如下：

| 接口或场景 | 实测结果 | 主要问题 |
| --- | --- | --- |
| 健康接口 | 聚合约 1936 QPS，P95 85ms | 单进程基础吞吐上限 |
| 题库列表 | 约 282 QPS，P95 844ms | 已使用 Redis 缓存，整体可用 |
| 题目详情 | 约 412 QPS，P95 577ms | 已使用 Redis 缓存，整体可用 |
| 学习仪表盘 | 约 146 QPS，P95 1746ms，少量非 200 响应 | 每次请求执行多组数据库查询 |
| 30 个用户同时提交 | 全部成功入队，平均 934ms，P95 1114ms | 提交前多次数据库计数和写入 |
| 30 个 Python 判题任务 | 2 个 worker 约 19.6 秒消化完成 | worker 与 API 共用进程，扩容不独立 |
| 队列积压期间读取题库列表 | 约 459 QPS，P95 359ms | 未观察到普通读取被判题队列拖慢 |

优化后的验收目标：

- 学习仪表盘在 200 QPS 下 P95 小于 500ms，非 200 响应率低于 0.1%。
- 题库列表和题目详情在 300 QPS 下 P95 小于 500ms。
- 100 个独立用户同时提交时，提交接口 P95 小于 500ms。
- 任意时刻，单用户活动任务不超过配置上限，全局 `PENDING` 不超过队列上限。
- Redis 或 worker 发生故障时，不产生重复判题、无限重试或无法恢复的任务。
- API 实例可以独立扩容，判题变慢时不会与普通请求争用同一进程的线程和堆内存。

## 2. 总体结构

```mermaid
flowchart LR
    U[用户请求] --> LB[Nginx / 负载均衡]
    LB --> API1[API 实例 1]
    LB --> API2[API 实例 2]

    API1 --> RC[Redis 缓存与原子准入]
    API1 --> DB[(MySQL)]
    API2 --> RC
    API2 --> DB

    DB --> W1[Judge Worker 实例 1]
    DB --> W2[Judge Worker 实例 2]
    W1 --> J[go-judge 沙盒池]
    W2 --> J
    W1 --> DB
    W2 --> DB
    W1 --> RC
    W2 --> RC
```

保留现有的数据库租约和任务状态机。API 负责准入和写任务，worker 负责领取、执行和结束任务；任何实例都可以失败退出，由租约机制恢复未完成任务。

## 3. 优化一：学习仪表盘缓存

### 3.1 当前瓶颈

当前入口是 `LearningController.dashboard`，最终调用 `LearningService.dashboard(userId)`。一次请求至少会执行：

- `LearningStatsMapper.dashboard(userId)` 汇总学习统计。
- `LearningStatsMapper.recommendations(userId, 3)` 计算推荐题目。
- 推荐结果依赖当前用户已经解决的题目和已发布题库。

这些结果不需要实时到每次刷新都重新计算。答案使用、提示查看、提交完成和题库发布已经提供明确的事件点，适合使用缓存失效。

### 3.2 缓存模型

新增 `LearningDashboardCacheService`，保持 `LearningService.dashboard` 对控制器返回相同对象。

缓存结构和 Redis Key：

```text
codeleap:learning:v1:generation:{userId}
codeleap:learning:v1:dashboard:{userId}:{generation}
```

每个用户维护一个递增的 `generation`。读取流程如下：

1. 读取用户当前 `generation`。
2. 按 `generation` 读取仪表盘 JSON。
3. 命中时反序列化返回。
4. 未命中时合并同一用户的并发回填，只允许一个请求查询数据库。
5. 查询完成后，把结果写入读取开始时对应的 `generation` 缓存。
6. 缓存失效时递增 `generation`，旧缓存自然不再被读取，并依靠 TTL 过期。

Key 包含 `generation` 可以避免下面的竞态：请求 A 查询到旧数据，失效动作已经完成，随后请求 A 又把旧数据写回当前缓存。递增 `generation` 后，A 只能写入旧代次，后续请求不会读取它。

默认参数：

```text
TTL：45 秒
TTL 抖动：±15%
单用户并发回填：每个实例内合并
空统计结果：同样缓存
```

回填时使用与 `ProblemCatalogCacheService` 类似的本地 `in-flight` 合并。它只合并同一个后端实例内的请求，不要求跨实例分布式锁。

### 3.3 失效点

下列事件必须递增对应用户的缓存代次：

| 事件 | 位置 | 原因 |
| --- | --- | --- |
| 创建提交 | `JudgeService.submit` 记录 `SUBMITTED` 后 | 最近学习活动发生变化 |
| 判题进入终态 | `JudgeTaskService.finish` 提交事务后 | 掌握数、待复习数、推荐题可能变化 |
| 查看提示 | `LearningService.recordEvent(HINT_VIEWED)` 后 | 从独立掌握转为需要复习 |
| 查看答案 | `AnswerService` 记录 `ANSWER_VIEWED` 后 | 掌握状态可能变化 |
| 新题目版本发布 | `ProblemVersionService.publish` 后 | 推荐题集合可能变化 |

失效必须在数据库事务提交后进行。可以复用 `ProblemCatalogCacheService.invalidateAfterCommit()` 的事务同步思路。

题库发布影响所有用户，不适合逐个递增用户 `generation`。使用一个全局代次拼入仪表盘缓存 Key：

```text
codeleap:learning:v1:catalog-generation
codeleap:learning:v1:dashboard:{userId}:{userGeneration}:{catalogGeneration}
```

用户事件只递增自己的代次；题库发布只递增全局代次，避免批量扫描用户 Key。

### 3.4 Redis 异常与观测

Redis 不可用时直接执行现有数据库查询，不阻断学习仪表盘。沿用项目现有的短熔断策略：记录一次警告，30 秒后重试 Redis。

新增指标：

```text
learning.dashboard.cache.hit
learning.dashboard.cache.miss
learning.dashboard.cache.load.duration
learning.dashboard.cache.redis.failure
learning.dashboard.cache.invalidations
```

## 4. 优化三：Redis 原子准入控制

### 4.1 当前问题

`JudgeService.submit` 当前按顺序执行以下操作：

1. 查询当前已发布题目版本。
2. 查询测试点数量。
3. 统计该用户 `PENDING/JUDGING` 数量。
4. 统计全局 `PENDING` 数量。
5. 执行每分钟提交限流。
6. 插入提交记录。
7. 同步插入学习事件。

其中三个 `COUNT` 操作位于提交热路径。即使部分查询命中索引，在大量用户同时提交时仍会竞争数据库、增加连接池占用，并使“检查后插入”之间存在微小竞态。

### 4.2 准入规则

一次提交必须同时满足：

- 用户每分钟提交数小于 `JUDGE_MAX_SUBMISSIONS_PER_MINUTE`。
- 用户当前 `PENDING + JUDGING` 数量小于 `JUDGE_MAX_ACTIVE_PER_USER`。
- 全局 `PENDING` 数量小于 `JUDGE_MAX_QUEUE_SIZE`。

三项检查和计数更新由一个 Redis Lua 脚本原子完成，不允许先分别检查再分别计数。

建议的数据结构：

```text
codeleap:judge:admission:rate:{userId}:{minute}     STRING    固定窗口次数
codeleap:judge:admission:user:{userId}:active       ZSET      ticketId -> ticketExpireAtMs
codeleap:judge:admission:pending                    ZSET      ticketId -> ticketExpireAtMs
codeleap:judge:admission:ticket:{ticketId}          HASH      userId/state/submissionId/expiresAt
```

`ticketId` 使用 UUID。ZSET 的 score 保存有效期，Lua 脚本先移除已过期 ticket，再统计有效数量。这样 API 在 Redis 计数成功后异常退出，未绑定到数据库提交的短时 ticket 会自动过期，不会永久占用名额。

### 4.3 Lua 脚本流程

脚本输入：

```text
userId、minute、ticketId、now、rateLimit、activeLimit、queueLimit、reservationTtl
```

执行顺序：

1. 清理该用户活动 ZSET 和全局等待 ZSET 中已过期的 ticket。
2. 获取当前分钟计数。
3. 检查用户活动数和全局 `PENDING` 数。
4. 准入失败时不增加任何计数，返回具体拒绝原因。
5. 准入成功时增加分钟计数，写入 ticket，并把 ticket 同时加入用户活动集合和全局等待集合。

拒绝原因分别映射为现有的 `429`：

```text
RATE_LIMITED
USER_ACTIVE_LIMIT
QUEUE_FULL
```

错误消息可以保持当前文案，便于前端兼容。

### 4.4 数据库绑定与失败补偿

数据库结构由现有数据库实例直接管理，为 `judge_submission` 增加可空且唯一的 `admission_ticket` 字段：

```sql
ALTER TABLE judge_submission
  ADD COLUMN admission_ticket VARCHAR(36) NULL,
  ADD UNIQUE KEY uk_judge_admission_ticket (admission_ticket);
```

提交顺序：

1. 调用 Redis 原子准入，取得 `ticketId`。
2. 在数据库事务中插入 `PENDING` 提交，并写入 `admission_ticket`。
3. 把 Redis ticket 绑定到 `submissionId`，保存 `state=PENDING`。
4. 调用 `wakeUp()` 或后续消息通知。

如果数据库插入失败，调用补偿脚本：

- 删除 ticket。
- 从用户活动集合移除 ticket。
- 从全局等待集合移除 ticket。
- 已消费的分钟提交次数不归还，避免恶意请求利用数据库错误重复消耗限流窗口。

如果数据库已经提交，但绑定 Redis ticket 时应用崩溃，任务仍会被 worker 正常领取。该任务在数据库中是 `PENDING`，但 Redis ticket 会在 TTL 后过期。流量恢复后，由校准任务按数据库状态补齐该用户的计数和全局计数。数据库永远是可恢复的事实来源。

### 4.5 状态流转

Redis 计数必须跟随任务状态变化：

| 状态变化 | Redis 动作 |
| --- | --- |
| 准入成功，写入 `PENDING` | ticket 位于用户活动集合和全局等待集合 |
| `PENDING -> JUDGING` | 从全局等待集合移除，保留在用户活动集合 |
| `JUDGING -> AC/WA/CE/TLE/MLE/OLE/RE/SE` | 从用户活动集合和 ticket 中删除 |
| 执行失败，回到 `PENDING` 等待重试 | 保留用户活动 ticket，重新加入全局等待集合 |
| worker 心跳 | 按数据库租约周期刷新活动 ticket 的有效期 |

状态更新在数据库提交成功后执行 Redis 动作。若进程在两者之间退出，任务会被租约机制重新领取，校准任务负责修复计数。

### 4.6 Redis 故障降级和数据校准

Redis 不可用时提供两种模式：

- `FAIL_CLOSED=false`：退回当前数据库统计路径，允许少量过度准入，但不影响提交可用性。
- `FAIL_CLOSED=true`：暂时返回 `503`，适合更重视队列稳定、可以接受短暂停止提交的环境。

默认选择回退数据库，与当前限流和验证码服务的降级策略一致。

校准任务每分钟执行一次，但只在发现漂移时写 Redis：

1. 抽查有活动 ticket 的用户，将 ZSET 有效数量与数据库 `PENDING/JUDGING` 数量比较。
2. 将全局等待 ZSET 与数据库中 `status=PENDING` 数量比较。
3. 差异超过阈值时发出告警，并在 Redis Lua 中按 ticket 集合增量修复，避免覆盖同时在途的新提交。

新增指标：

```text
judge.admission.allowed
judge.admission.rejected{reason}
judge.admission.redis.fallback
judge.admission.counter.drift
judge.admission.ticket.expired
judge.admission.reconcile.duration
```

## 5. 优化五：Web API 与判题 Worker 拆分

### 5.1 当前问题

`JudgeTaskService` 同时承担：

- 固定线程池和信号量。
- 定时领取任务。
- 任务编译、运行和结果写入。
- 租约续期和过期任务回收。
- 完成事件发布。

这些能力目前与 `JudgeController`、题库、登录接口运行在同一个 Spring Boot 进程中。即使判题只占用 2 个 worker，部署、堆内存、线程、连接池和 GC 仍与 API 相互影响。

### 5.2 进程角色

继续使用同一个 JAR，通过环境变量控制进程角色，避免维护两套代码：

```text
JUDGE_ROLE=api
judge.worker.enabled=false
server.port=8080

JUDGE_ROLE=worker
judge.worker.enabled=true
server.port=8081
```

API 实例不创建判题线程池，也不注册 `dispatch` 和租约回收调度器。Worker 实例不对外暴露业务 API，可以只保留独立管理端口供健康检查和指标采集使用。

建议拆分类：

```text
JudgeSubmissionService  API 侧提交、准入、状态查询、历史查询
JudgeQueueRepository    claim、lease、retry、状态事务
JudgeWorker             worker 调度器、线程池和生命周期
JudgeProcessor          编译、运行、测试点处理和结果写入
JudgeAdmissionService   Redis 原子准入、补偿和状态同步
```

Web Controller 不再直接依赖带有线程池和调度器的 `JudgeTaskService`。提交成功后的通知由可选的 `JudgeWakeupPublisher` 完成，第一版仍可保留数据库轮询。

### 5.3 Worker 配置

新增 worker 配置：

```yaml
judge:
  worker:
    enabled: ${JUDGE_WORKER_ENABLED:false}
    concurrency: ${JUDGE_WORKER_CONCURRENCY:2}
    languages: ${JUDGE_WORKER_LANGUAGES:cpp,java,python,rust,javascript}
    claim-batch-size: ${JUDGE_WORKER_CLAIM_BATCH_SIZE:1}
```

保持现有规则：

- `concurrency` 使用固定线程池和有界队列，不根据单次突发无限创建线程。
- 多个 worker 通过数据库状态条件和租约竞争领取任务。
- 总 worker 并发数不应超过所有 go-judge 实例可同时执行的沙盒数量。
- 若 go-judge 使用多个实例，后续给 `GoJudgeClient` 增加实例列表和失败节点摘除；第一版先确保 worker 与现有判题机容量匹配。

### 5.4 部署方式

`docker-compose.yml` 增加同镜像的 `judge-worker` 服务：

```yaml
services:
  server:
    environment:
      JUDGE_ROLE: api
      JUDGE_WORKER_ENABLED: "false"

  judge-worker:
    image: code-leap-server:${IMAGE_TAG:-local}
    environment:
      JUDGE_ROLE: worker
      JUDGE_WORKER_ENABLED: "true"
      JUDGE_WORKER_CONCURRENCY: "2"
      JUDGE_URL: ${JUDGE_URL}
      JUDGE_AUTH_TOKEN: ${JUDGE_AUTH_TOKEN:?JUDGE_AUTH_TOKEN must be set}
```

生产环境还应满足：

- 只有 worker 能访问 go-judge，API 不直接访问 go-judge。
- `JUDGE_AUTH_TOKEN` 必须非空，5050 端口只允许 worker 所在网络访问。
- 当前 `deploy/docker-compose.yml` 中的 `JUDGE_AUTH_TOKEN` 默认值为空，拆分部署时必须同步修正，不能继续以空 Token 上线。

### 5.5 优雅停止和隔离

- Worker 收到停止信号后停止领取新任务，等待当前任务完成；超过等待窗口的任务保留 `JUDGING`，停止续租，由其他 worker 在租约过期后接管。
- API 实例停止只影响接口；不会丢失已写入数据库的任务。
- Worker 的 readiness 检查数据库、Redis 和 go-judge。API 的 readiness 不应因为临时判题机异常而全部摘除，否则用户连登录和题库都无法使用。
- API 与 worker 使用独立 JVM 参数、容器资源限制和自动扩缩容规则。

## 6. 配置与部署变更

建议新增以下配置，并保持默认关闭或使用兼容值，便于分阶段灰度：

```yaml
learning:
  dashboard-cache:
    enabled: ${LEARNING_DASHBOARD_CACHE_ENABLED:false}
    ttl: ${LEARNING_DASHBOARD_CACHE_TTL:45s}

judge:
  admission:
    redis-enabled: ${JUDGE_ADMISSION_REDIS_ENABLED:false}
    fail-closed: ${JUDGE_ADMISSION_FAIL_CLOSED:false}
    reservation-ttl: ${JUDGE_ADMISSION_RESERVATION_TTL:30s}
    reconcile-interval: ${JUDGE_ADMISSION_RECONCILE_INTERVAL:60s}
  worker:
    enabled: ${JUDGE_WORKER_ENABLED:false}
    concurrency: ${JUDGE_WORKER_CONCURRENCY:2}
    languages: ${JUDGE_WORKER_LANGUAGES:cpp,java,python,rust,javascript}
```

数据库字段变更直接连接目标数据库执行，不与应用功能开关绑定，也不在项目源码中保存迁移或建表 SQL。新增字段允许旧版本代码忽略它，因此可以先升级数据库再灰度代码。

## 7. 实施顺序

### 阶段 0：建立基线和回归数据

- 保留本次 k6 场景和统计口径。
- 在接近生产网络的 Redis、MySQL 和 go-judge 环境重新记录基线。
- 为学习仪表盘、提交并发、队列上限和 worker 多实例领取增加集成测试。
- 确认 go-judge 实际最大并行数，以及单题编译、运行和结果写入耗时。

### 阶段 1：上线学习仪表盘缓存

- 实现缓存读取、代次失效、并发回填和 Redis 降级。
- 先在测试环境验证提示查看、答案查看、提交完成、题库发布都会使缓存失效。
- 以功能开关灰度，观察命中率、数据库查询量和 P95。
- 达到仪表盘目标后，再进入准入控制改造。

### 阶段 2：上线 Redis 原子准入

- 先记录数据库当前准入结果和 Redis 计算结果，开启“影子比对”，暂不阻止请求。
- 对齐差异后开启准入拦截，并使用补偿、租约刷新和校准任务。
- 压测证明用户活动数、全局等待数和每分钟次数均不会超过配置上限。
- 模拟数据库写失败、Redis 中断、绑定中断和 worker 重试，确认计数可恢复。

### 阶段 3：拆分判题 worker

- 先部署一个 `judge.worker.enabled=true` 的独立 worker，但不立即停止 API 内 worker，观察多个实例是否能安全竞争任务。
- 确认没有重复执行和租约异常后，关闭所有 API 实例上的 worker。
- 增加第二个 worker，并逐步提高总并发到 go-judge 容量上限。
- 配置独立健康检查、日志标识和监控面板。

### 阶段 4：复测与容量结论

重复相同压力测试，并增加长队列测试：

- 100 个独立用户同时提交。
- 队列接近上限时持续提交，验证多余请求返回 `429`。
- 判题积压期间持续请求题库、题目详情和学习仪表盘。
- 在判题过程中重启 API 和 worker，验证任务不丢失、不重复执行。
- 根据最久等待时间和 worker 利用率决定是否继续增加 go-judge 和 worker。

## 8. 测试清单

### 8.1 仪表盘缓存

- 同一用户并发请求只回源一次。
- 查看提示、查看答案、提交创建和判题完成会使缓存失效。
- 读取期间发生失效，旧查询结果不会覆盖新代次。
- 题库发布会改变推荐题，但不需要逐个删除所有用户 Key。
- Redis 不可用时自动回退数据库。
- 缓存内容损坏时删除条目并回源，不影响页面。

### 8.2 Redis 原子准入

- 1000 个并发请求竞争同一用户 3 个名额，最多 3 个成功。
- 1000 个并发请求竞争 200 个队列名额，`PENDING` 不超过 200。
- 同一个 Lua 调用中同时检查频率、用户并发和全局队列，拒绝请求不产生计数。
- 数据库插入失败后 ticket 被补偿删除。
- 进程在 Redis 成功与数据库插入之间退出，ticket 自动过期。
- `PENDING -> JUDGING -> AC` 和 `JUDGING -> PENDING -> JUDGING` 的计数正确。
- Redis 清空、超时或返回异常时按配置降级。
- 校准任务只修复漂移，不覆盖并发中的新 ticket。

### 8.3 Worker 拆分

- API 角色不创建 worker 线程和调度器。
- 两个 worker 同时领取同一批任务，每条任务只执行一次。
- worker 在处理中被终止，租约到期后由另一个 worker 接管。
- 超过最大重试次数后进入 `SE`，不会无限恢复。
- 跨实例判题完成后，正在等待结果的 API 实例能收到完成通知。
- Worker 停止时不会领取新任务，当前任务按策略完成或释放。

## 9. 监控与告警

新增或完善以下指标：

```text
learning.dashboard.cache.hit.ratio
learning.dashboard.cache.load.duration
judge.admission.allowed / rejected
judge.admission.redis.fallback
judge.admission.counter.drift
judge.tasks.active{instance,role}
judge.queue.pending
judge.queue.oldest.pending.seconds
judge.attempt.duration
hikaricp.connections.active / pending
http.server.requests{uri,status}
```

建议告警条件：

- 仪表盘缓存命中率持续低于 70%。
- Redis 准入降级持续超过 1 分钟。
- 准入计数与数据库差异为零以外的值超过 2 个校准周期。
- 最久等待时间持续超过 30 秒。
- Hikari 等待连接线程持续大于 0。
- Worker 活跃数达到并发上限且最久等待时间继续上升。
- `JUDGE_AUTH_TOKEN` 未配置或 go-judge 不可用。

## 10. 风险与回滚

| 风险 | 处理方式 |
| --- | --- |
| Redis 计数漂移 | MySQL 为最终事实来源，提供有限期 ticket、状态同步和漂移校准 |
| 仪表盘展示短暂滞后 | TTL 45 秒，关键事件主动失效；可缩短 TTL 或关闭功能开关 |
| 缓存回填把旧数据写回 | Key 包含用户代次和题库代次，失效只递增代次 |
| Redis 中断导致提交不可用 | 默认回退数据库准入路径；需要严格限流的环境可配置失败关闭 |
| 拆分后没有 worker 领取任务 | 在确认独立 worker 正常运行前保留 API 内 worker，最后再关闭 |
| Worker 扩容超过判题机能力 | 总 worker 并发不超过 go-judge 可执行沙盒数，按最久等待时间调整 |
| API 与 worker 发布版本不一致 | 数据库字段和接口保持向后兼容，先由外部流程升级数据库，再滚动更新进程 |

每一项功能都保留独立开关。出现问题时可以分别关闭仪表盘缓存、退回数据库准入、重新启用 API 内 worker，不需要回滚数据库结构。

## 11. 暂不在本次范围

- RabbitMQ 或 Kafka 消息队列。
- MySQL 读写分离和只读副本。
- 多项 go-judge 地址负载均衡。
- 判题结果分析、指标和日志接入独立可观测性平台。

完成本文三项优化后，如果数据库轮询仍限制 worker 扩缩容，优先评估 Redis Streams；当任务需要更强的持久化路由、死信队列和多团队隔离时，再引入 RabbitMQ。

## 12. 实施状态

2026-12-17 已完成第一阶段实施：

- 学习仪表盘代次缓存、并发回填、事件失效、Redis 降级和监控指标已接入。
- Redis Lua 原子准入、数据库准入票据、状态同步、失败补偿、墓碑防并发恢复和定时校准已接入。
- API 与 worker 已支持按角色部署，Compose 增加 `judge-worker` 服务。
- 准入票据字段和索引已经直接应用到当前数据库；项目不保存生产库 SQL 文件。
- 定向与完整后端测试通过；真实 Redis、API 和独立 worker 联调通过。

固定 100 VU 的优化后仪表盘压力测试约为 757 QPS、P95 181ms、0 失败。
