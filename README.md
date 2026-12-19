# CodeLeap

在线判题与代码学习平台。

- `code-leap-server`：Spring Boot 4.2 / Java 17，MyBatis-Flex、MySQL、Redis、Spring Security（JWT）、Actuator
- `code-leap-web`：Vue 3、Vite、Element Plus（按需加载）、Pinia
- `deploy`：前后端多阶段镜像、Compose、Nginx、go-judge 镜像说明

## 本地启动

本地数据库、Redis 和判题机地址写在 `code-leap-server/src/main/resources/application-local.yml`（已被 Git 忽略）：

- `spring.datasource.*`
- `spring.data.redis.*`
- `judge.base-url`

默认激活 `local` profile。数据库结构和数据由现有数据库实例统一管理；应用默认关闭 Flyway，项目源码中不保存生产库建表或迁移 SQL。

```bash
# 后端（首次会下载 Maven 依赖）
cd code-leap-server && mvn spring-boot:run

# 前端
cd code-leap-web && npm install && npm run dev
```

- 后端存活检查：`http://localhost:8080/api/health/live`
- 后端就绪检查：`http://localhost:8080/api/health/ready`
- 前端：`http://localhost:5173`，开发服务器会把 `/api` 代理到后端

## 基本配置

公开的 `application.yml` 只放环境变量占位符，本地值写 `application-local.yml`。

| 变量 | 说明 |
| --- | --- |
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | MySQL JDBC URL、账号、密码 |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | Redis 地址、端口、密码 |
| `JWT_SECRET` / `JWT_EXPIRE` | HS256 密钥（至少 32 字节）、访问令牌有效期（默认 15 分钟） |
| `AUTH_REFRESH_EXPIRE` | HttpOnly 刷新会话有效期（默认 30 天） |
| `AUTH_COOKIE_SECURE` | 刷新 Cookie 是否只通过 HTTPS 发送；生产 HTTPS 环境应设为 `true` |
| `AUTH_CACHE_TTL` | Redis 中会话、用户状态和角色上下文的最长缓存时间（默认 10 分钟） |
| `LOGIN_MAX_FAILED_PER_USER` / `LOGIN_MAX_FAILED_PER_IP` | 登录失败限流阈值，默认同一账号 5 次、同一 IP 30 次 |
| `LOGIN_FAILURE_WINDOW_SECONDS` | 登录失败计数窗口，默认 900 秒 |
| `MAIL_HOST` / `MAIL_PORT` | SMTP 主机和端口，例如 `smtp.qq.com`、`587` |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | SMTP 发件账号和授权码，建议仅通过环境变量或本地忽略配置提供 |
| `EMAIL_CODE_TTL` / `EMAIL_CODE_RESEND_COOLDOWN` | 邮箱验证码有效期和重发间隔，默认 10 分钟、60 秒 |
| `EMAIL_CODE_MAX_ATTEMPTS` | 单个验证码允许的最大错误次数，默认 5 次 |
| `EMAIL_CODE_REDIS_ENABLED` | 是否使用 Redis 保存邮箱验证码；多实例部署应保持开启 |
| `JUDGE_URL` | go-judge 地址，默认 `http://47.94.207.87:5050`；部署时可用环境变量覆盖 |
| `JUDGE_AUTH_TOKEN` | go-judge 启用 `-auth-token` 后使用的 Bearer Token；生产环境应与判题机保持一致 |
| `JUDGE_PARALLELISM` | worker 数（默认 2），不应超过 go-judge 的 `--parallelism` |
| `JUDGE_WORKER_ENABLED` / `JUDGE_WORKER_CONCURRENCY` | 当前进程是否为 worker 及独立 worker 并发数；拆分部署时 API 设 `false`、worker 设 `true` |
| `JUDGE_ADMISSION_REDIS_ENABLED` | 是否使用 Redis Lua 原子执行提交频率、用户活动任务和全局等待队列准入（默认开启） |
| `JUDGE_MAX_SUBMISSIONS_PER_MINUTE` | 单用户每分钟提交上限（默认 10） |
| `JUDGE_MAX_ACTIVE_PER_USER` | 单用户同时排队或判题的提交上限（默认 3） |
| `JUDGE_MAX_QUEUE_SIZE` | 全局等待队列上限（默认 200） |
| `JUDGE_RESULT_CACHE_REDIS_ENABLED` / `JUDGE_RESULT_CACHE_TTL` | 已完成判题结果是否写入 Redis 及有效期（默认开启、30 分钟） |
| `JUDGE_EVENTS_REDIS_ENABLED` | 是否通过 Redis 在多个后端实例间转发判题完成事件（默认开启） |
| `JUDGE_MAX_ATTEMPTS` | 单个任务最多领取次数（默认 3） |
| `JUDGE_LEASE_SECONDS` | worker 任务租约时长（默认 180 秒） |
| `JUDGE_CASE_BATCH_SIZE` | 单次请求提交给判题机的测试点数（默认 8） |
| `PROBLEM_SEARCH_FULLTEXT_ENABLED` | 标题搜索是否使用 MySQL ngram 全文索引（默认开启） |
| `PROBLEM_CACHE_REDIS_ENABLED` / `PROBLEM_CACHE_TTL` | 公开题库是否使用 Redis 缓存及基础有效期（默认开启、10 分钟） |
| `LEARNING_DASHBOARD_CACHE_ENABLED` / `LEARNING_DASHBOARD_CACHE_TTL` | 学习仪表盘是否使用代次缓存及有效期（默认开启、45 秒） |
| `ALIYUN_OSS_ENDPOINT` | 阿里云 OSS 地域节点，例如 `oss-cn-beijing.aliyuncs.com` |
| `ALIYUN_OSS_BUCKET` | 头像 Bucket 名称 |
| `ALIYUN_OSS_ACCESS_KEY_ID` / `ALIYUN_OSS_ACCESS_KEY_SECRET` | 有该 Bucket 读写权限的 AccessKey，必须通过环境变量或本地忽略配置提供 |

`SPRING_PROFILES_ACTIVE=prod` 会启用 `application-prod.yml`，关闭 MyBatis SQL 参数输出，防止源代码、测试数据和密码哈希进入日志。

登录失败次数会在账号和来源地址两个维度计数；达到阈值后返回 `429`，登录成功后清除该账号和来源地址的失败计数。Redis 不可用时退回单实例内存计数。

注册必须先验证邮箱；登录支持“用户名或邮箱 + 密码”和“邮箱 + 验证码”；忘记密码通过邮箱验证码重置。验证码使用安全随机数生成，服务端只保存加盐摘要，默认 10 分钟过期、一次性消费、最多允许 5 次错误尝试，并限制重复发送频率。

访问令牌只携带短期 JWT。刷新令牌保存在 HttpOnly、SameSite=Lax 的 Cookie 中，服务端数据库只保存其 SHA-256 哈希；页面重新打开时会自动刷新访问令牌，每次刷新都会轮换令牌。退出登录、修改密码或管理员禁用账号会撤销对应会话，已签发的访问令牌随即失效。

已登录请求优先从 Redis 读取会话、账号状态和角色，缓存未命中时才组合查询数据库；角色调整、禁用账号、改密和退出会主动清除缓存。前端会保存非敏感用户摘要，页面刷新时立即渲染并后台校验，访问令牌到期前也会主动刷新。

## 判题执行模型

- 五种语言：`cpp`、`java`、`python`、`rust`、`javascript`；代码全部交给独立 go-judge 服务执行。
- 提交先写入 `judge_submission` 的 `PENDING` 状态，再由固定 worker 领取。
- 领取任务会取得租约并增加尝试次数；执行线程定期续租。进程中断、判题机异常或结果写库失败后，过期租约会被重新领取。
- 可重试异常按退避时间重新排队，达到最大尝试次数后进入 `SE`，不会无限占用 worker。
- 提交入口同时限制单用户频率、单用户活动任务数和全局等待队列长度，超限返回 HTTP `429`。
- 状态包括 `PENDING`、`JUDGING`、`AC`、`WA`、`TLE`、`MLE`、`OLE`、`RE`、`CE`、`SE`。
- 题目限制会叠加语言倍率，并应用语言最低启动时间和内存兜底，避免极低限制把正常的 JVM、Node 启动误判为超时或内存超限。
- 程序实际耗时超过限制即判为超时；输出窗口为期望输出两倍加 1KB，最低 64KB、最高 32MB。被 go-judge 截断的输出也会识别为 `OLE`。
- 业务层会把语言倍率后的题目时间、内存限制传给判题机，并在收到结果后再次核验实测 CPU/墙钟时间与内存；即使输出正确或上游返回 `Accepted`，超限提交仍会被改判为 `TLE` 或 `MLE`。
- 判题只接受完整程序：C++/Rust 需要入口函数，Java 使用默认包且主类名为 `Main`，Python/JavaScript 直接从标准输入读取测试数据并向标准输出写答案。后端不会拼接题目驱动或改写用户提交的源码。

生产环境必须给 go-judge 配置 `-auth-token`，并在后端设置相同的 `JUDGE_AUTH_TOKEN`。同时应在安全组或主机防火墙中限制 5050 端口，只允许后端服务器访问，防止外部请求绕过平台限流并占满沙盒。就绪接口的 `components.judgeAuth` 会显示 `CONFIGURED` 或 `MISSING`。

前端使用按需加载的 CodeMirror，提供行号、语法高亮和括号匹配；每道题按语言在浏览器保存草稿。结果页展示逐测试点结果，判题运行期间通过带鉴权的长轮询等待完成通知，页面切到后台时暂停，网络中断后会自动退避恢复，也可以手动刷新。

## 数据库

项目直接连接已有 MySQL 实例，结构升级和数据修复由开发或运维人员连接目标数据库执行。Spring Boot 启动时不自动执行 DDL；当前数据库已包含题目版本、学习闭环、诊断字段和判题准入票据等结构。后续正式发布仍必须通过五语言参考解验题。

## 提交日历与活动归档

提交成功后，事务提交回调会把当天活动写入 Redis，并通过同一个 Lua 脚本投递 Redis Streams 消息，避免出现“计数成功但消息丢失”的半成功状态。Redis 数据按用户和自然月分 Key：默认使用 Hash `HINCRBY` 计次；设置 `ACTIVITY_MODE=bitmap` 后改用 Bitmap `SETBIT` 做签到。月度 Key 保留 24 个月，过期时间固定在月初后 24 个月。

`ActivityArchiveConsumer` 使用 Redis Streams 消费组按批读取消息，每批在一个 MySQL 事务里写幂等事件日志和日聚合；提交失败的消息留在 Pending 列表重试，闲置消息可由其他实例接管。事件日志以 `submission:{id}` 为主键，因此数据库已提交但还没来得及 `XACK` 的消息重放时也不会重复累计。

`GET /api/activity/heatmap` 固定拼接结束日所在月及之前月份，共覆盖 13 个自然月，返回恰好 365 天的 `days` 数组，以及总提交次数、提交天数、当前连续天数、最长连续天数和单日峰值。Redis 缺失的月份会一次查询 MySQL 归档并回灌到 Redis；Redis 不可用时仍可从 MySQL 返回热力图。

上线前先执行 [docs/sql/2026-12-19-user-activity.sql](docs/sql/2026-12-19-user-activity.sql)。脚本会从现有 `judge_submission` 幂等补齐历史事件和日聚合，首次打开热力图时再按缺失月份回灌 Redis。相关配置项均带默认值：`ACTIVITY_MODE`、`ACTIVITY_RETENTION_MONTHS`、`ACTIVITY_ZONE`、`ACTIVITY_ARCHIVE_ENABLED`、`ACTIVITY_ARCHIVE_BATCH_SIZE` 和 `ACTIVITY_ARCHIVE_POLL_INTERVAL_MS`。

## 每日推荐

每日凌晨 `00:05` 的定时任务会使用 `SET NX EX` 获取按日期隔离的 Redis 分布式锁。抢到锁的实例先把昨天的判题提交按题聚合到 MySQL `daily_stats`，再计算今天推荐上限 `N` 并 upsert 到 `daily_recommend_config`，最后把当天配置和已发布题池写入 Redis，TTL 为 25 小时。数据库写入与 Redis 刷新相互独立：Redis 刷新失败不会丢失已提交的 MySQL 配置。

正常情况下目标推荐量为 `ceil(昨日提交总数 / 20)`，再按 `30%` 的权重与前一日 `N` 做指数平滑，并限制在 `1–5`。昨日提交为零时使用默认量 `1` 进入冷启动随机；聚合数据不完整时保留上一份有效配置。在线接口 `GET /api/problem/daily` 优先只读 Redis，缓存缺失才读取 MySQL 当日配置与候选池，仍缺失则沿用最近一份配置，最高回退到默认配置。抽样使用当天日期作为种子，因此同一天所有实例返回稳定结果。

上线前执行 [docs/sql/2026-12-19-daily-recommendation.sql](docs/sql/2026-12-19-daily-recommendation.sql)。推荐任务参数可通过 `DAILY_RECOMMEND_CRON`、`DAILY_RECOMMEND_DEFAULT_LIMIT`、`DAILY_RECOMMEND_MIN_LIMIT`、`DAILY_RECOMMEND_MAX_LIMIT`、`DAILY_RECOMMEND_VOLUME_PER_SLOT`、`DAILY_RECOMMEND_SMOOTHING_FACTOR` 和 `DAILY_RECOMMEND_CACHE_TTL` 覆盖。

## 我的题单

用户可从题库列表的星标按钮把当前已发布题目加入一个或多个收藏夹。收藏夹和题目关联分别持久化到 MySQL `problem_favorite_folder`、`problem_favorite_item`；新用户首次访问会自动创建“默认收藏夹”，旧版 `user_problem_favorite` 数据会迁移到默认收藏夹。收藏夹接口为 `GET/POST /api/problem/favorite-folders`，题目归入或移出收藏夹使用 `POST/DELETE /api/problem/favorite-folders/{folderId}/problems/{problemId}`。上线前依次执行 [2026-12-19-problem-favorites.sql](docs/sql/2026-12-19-problem-favorites.sql) 和 [2026-12-20-favorite-folders.sql](docs/sql/2026-12-20-favorite-folders.sql)。

## 题号

页面展示的业务题号来自 `problem.problem_no`，与数据库主键 `problem.id` 分离。旧题库按稳定顺序生成 `1..N`，后续新建题目自动取下一个题号；列表、详情、每日一题和收藏夹统一使用该字段。存量环境执行 [docs/sql/2026-12-20-problem-number.sql](docs/sql/2026-12-20-problem-number.sql)。

## 题目版本与学习闭环

- `problem` 及关联的模板、测试点、提示和参考答案表是管理员工作副本。新建或编辑只修改草稿，不会直接改变公开题库。
- 管理员通过 `POST /api/admin/problems/{id}/versions` 固定当前工作副本并执行发布验题。编程题必须在 go-judge 中编译并运行五种语言参考解，全部通过全部测试点后才进入待发布状态。
- 通过 `POST /api/admin/problems/{id}/versions/{versionId}/publish` 发布后，新提交会写入 `problem_version_id`；worker 只读取该版本的题目限制和测试点快照。历史提交继续指向原版本。
- 学习流程按当前题目版本统计有效作答。首次可运行失败开放第一条渐进提示，第二次有效失败且至少一次代码能够运行后开放完整参考答案；直接 AC 也会开放答案。
- 没有查看提示或参考答案的 AC 记为独立掌握；借助过提示或答案的 AC 进入待间隔复习。判题状态、失败测试点、尝试次数和提示访问事件共同生成下一步建议。

后端测试使用 H2 和 `src/test/resources/schema.sql`，不依赖本机 MySQL、Redis 或真实判题机；前端提供 `npm test` 组件测试和 `npm run test:e2e` 浏览器测试。

## 数据访问

- 持久层统一使用 MyBatis-Flex 1.11.8，Mapper 继承 `com.mybatisflex.core.BaseMapper`。
- 自增主键使用 `@Id(keyType = KeyType.Auto)`，手动 UUID 会话主键使用 `KeyType.None`；逻辑删除通过 `@Column(isLogicDelete = true)` 声明。
- 新增记录统一使用 `insertSelective` 保留数据库默认值；需要写入 NULL 的更新使用 `UpdateWrapper` 构造显式更新字段。
- 对外分页结构由 `PageResult` 保持 `records/total/size/current/pages` 不变，前端接口协议不受 ORM 更换影响。

## 接口约定

- 统一前缀 `/api`，响应体为 `{ "code": 0, "message": "ok", "data": ... }`。
- 常规错误使用 `400`、`401`、`403`、`404`、`409`、`429`、`500` 等 HTTP 状态码，业务码与之一致。
- 除 `/api/health/**`、登录、刷新、退出和注册外，其余接口均需 `Authorization: Bearer <token>`。
- `/api/admin/**` 和管理端监控端点 `/api/actuator/**` 需要 `ADMIN` 角色。
- 分页参数为 `pageNum`、`pageSize`，响应包含 `records`、`total`、`size`、`current`、`pages`。

题库接口与筛选参数保持原有约定；题目列表的标签采用批量查询，按标签筛选直接使用数据库分页和 `EXISTS`，不会先把全部题目 ID 加载到内存。标题搜索对至少两个字符的关键词使用 ngram 全文索引，短关键词自动回退到 `LIKE`。

登录用户可通过 `GET /api/problem/{id}/test-cases` 查看题目的测试点输入和期望输出，题目详情页会按需展开这些内容。

判题接口：

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| POST | `/api/judge/submit` | 登录 | 请求体 `{ problemId, language, code }`，返回提交 ID |
| GET | `/api/judge/{id}` | 登录 | 只能查询自己的提交状态和结果 |
| GET | `/api/judge/history` | 登录 | 当前用户的分页提交历史，支持 `pageNum`、`pageSize`、`problemId`；列表不含源代码 |

提交详情只向提交者返回源代码，结果页可以展开查看并再次提交；用户可以从侧栏“提交记录”或题目详情进入历史列表。

参考答案模块：

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/answer/{problemId}/access` | 登录 | 查询当前版本的有效尝试、可用提示数、掌握状态和答案是否解锁 |
| GET | `/api/answer/{problemId}` | 登录 | 两次有效未通过（至少一次可运行）或 AC 后返回当前版本的参考答案，否则返回 `403` |
| GET | `/api/admin/problems/{problemId}/answer` | 管理员 | 编辑题目时读取现有参考答案 |
| PUT | `/api/admin/problems/{problemId}/answer` | 管理员 | 单独更新参考答案 |

题目详情和列表接口不包含参考答案。管理员新建或编辑题目时必须提交 `referenceAnswer` 思路说明、包含五种语言的 `referenceSolutions`，并可提交按顺序解锁的 `hints`。解锁后的答案接口同时返回 `content`、`solutions`，前端使用宽屏答案弹窗按语言展示并支持复制代码。

学习闭环接口：

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/learning/problems/{problemId}` | 登录 | 当前版本的掌握状态、最新诊断、提示进度和下一题 |
| GET | `/api/learning/problems/{problemId}/hints/{level}` | 登录 | 按有效失败次数开放第 1～3 条提示，并记录查看事件 |
| GET | `/api/learning/dashboard` | 登录 | 学习汇总、最近诊断和下一步练习 |
| GET | `/api/learning/diagnoses` | 登录 | 分页查询错因诊断；支持 `startTime`、`endTime`、`keyword`，仅包含 CE/WA/TLE/MLE/OLE/RE 提交 |

头像接口：

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| POST | `/api/user/avatar` | 登录 | Multipart 字段 `file`，更换当前用户头像 |
| DELETE | `/api/user/avatar` | 登录 | 移除当前头像并删除 OSS 对象 |

头像单文件上限为 20MB，支持 JPEG、PNG、GIF、WebP、BMP、AVIF。服务端根据文件头识别真实格式并生成随机对象名，不接受 SVG。旧头像只会在新头像写入数据库成功后删除；公开配置中不保存 AccessKey。

## 健康检查与指标

- `GET /api/health/live`：只判断应用进程是否能响应，用作容器存活检查。
- `GET /api/health/ready`：依次检查 MySQL、Redis 和 go-judge，任意一项失败返回 `503` 及分项状态。
- `GET /api/actuator/prometheus`：Prometheus 格式指标，仅管理员可访问。

判题指标包括当前执行任务数、等待队列数量、最久等待时间、单次尝试耗时，以及按终态状态统计的完成数量。

判题机支持一次请求运行多个测试点，默认每批 8 个（`JUDGE_CASE_BATCH_SIZE`）。每个已执行测试点的状态、耗时、内存和错误说明保存在 `judge_case_result`，不保存隐藏输入和期望输出；提交详情只向提交者返回这些测试点结果。

## 构建与部署

```bash
cd deploy
MYSQL_ROOT_PASSWORD='数据库 root 密码' \
MYSQL_APP_PASSWORD='应用数据库密码' \
REDIS_PASSWORD='Redis 密码' \
JWT_SECRET='至少32字节的随机密钥' \
JUDGE_URL='http://判题机IP:5050' \
JUDGE_AUTH_TOKEN='与判题机一致的随机 Token' \
docker compose up -d --build
```

- `server` 镜像在 Maven 多阶段构建中执行全部测试，再复制可执行 JAR。
- Compose 使用同一个后端镜像启动 API 和 `judge-worker` 两种角色；API 关闭本地 worker，判题任务由独立 worker 领取。
- `web` 镜像在 Node 多阶段构建中执行 `npm ci` 和 `npm run build`，最终由 Nginx 提供静态文件。
- MySQL 使用独立应用账号；Compose 默认不向宿主机暴露 MySQL 和 Redis 端口。
- 本机调试需要使用数据库端口时，可叠加 `docker-compose.dev.yml`，它只绑定 `127.0.0.1`。
- go-judge 按 [deploy/judge/README.md](deploy/judge/README.md) 独立部署；不要把判题容器和业务服务放在同一信任边界。

仅重新构建镜像可以执行 `sh deploy/build.sh`，可用 `IMAGE_TAG=<提交号>` 固定镜像版本。
