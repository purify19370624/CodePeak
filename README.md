# CodeLeap

在线判题 + AI 错误归因平台。

- `code-leap-server`：Spring Boot 4.2 / Java 17，MyBatis-Plus + MySQL + Redis + Sa-Token
- `code-leap-web`：Vue 3 + Vite + Element Plus + Pinia
- `deploy`：Dockerfile、docker-compose（mysql / redis / server / nginx）

## 本地启动

```bash
# 1. 起依赖（或用自己的 MySQL / Redis，直接改环境变量）
cd deploy && docker compose up -d mysql redis

# 2. 后端（首次会下载 Sa-Token 依赖）
cd code-leap-server && mvn spring-boot:run

# 3. 前端
cd code-leap-web && npm install && npm run dev
```

启动后：后端 `http://localhost:8080/api/health`，前端 `http://localhost:5173`（`/api` 已代理到后端）。

## 配置项（自己填）

都在 `code-leap-server/src/main/resources/application.yml`，用环境变量覆盖，括号内是默认值：

| 变量 | 说明 |
| --- | --- |
| `DB_HOST` / `DB_PORT` | 数据库地址（localhost / 3306） |
| `DB_NAME` | 库名（code_leap） |
| `DB_USERNAME` / `DB_PASSWORD` | 账号密码（root / 空） |
| `REDIS_HOST` / `REDIS_PORT` | Redis 地址（localhost / 6379） |
| `REDIS_PASSWORD` / `REDIS_DATABASE` | 密码（空）、库号（0） |

单测用 H2 内存库（`src/test/resources/application-test.yml`），不依赖本机 MySQL、Redis。

## 接口规范

- 统一前缀 `/api`（`server.servlet.context-path`），路径按模块分组，如 `/api/problem/list`。
- 统一响应体：`{ "code": 0, "message": "ok", "data": ... }`，`code = 0` 表示成功，非 0 等于 HTTP 状态码；失败时 `data` 为 `null`。
- 错误码：`400` 参数错误、`401` 未登录/登录过期、`403` 无权限、`404` 接口不存在、`500` 服务端异常。异常统一由 `GlobalExceptionHandler` 包装，Controller 里不要自己拼错误 JSON。
- 校验：请求体用 `@Valid` + `jakarta.validation` 注解，Controller 类加 `@Validated` 后 `@RequestParam` 也能校验；校验失败自动返回 400 + 具体字段信息。
- 认证：Sa-Token，登录后前端从响应头或登录接口拿到 token，后续请求带 `satoken: <token>`。除 `/api/health`、登录注册外，全站要求登录。
- 分页：用 MyBatis-Plus 的 `Page<T>`，请求参数固定 `pageNum`、`pageSize`（从 1 开始），响应 `data` 为 `{ records, total, size, current, pages }`。
- 跨域：`CorsConfig` 只放行 `localhost`/`127.0.0.1` 开发端口；生产走 nginx 同源转发 `/api`，不跨域。

## 数据访问约定

- Mapper 接口放在各模块 `mapper` 子包，接口上标 `@Mapper`（不做全包扫描，避免把 service 接口误注册成 Mapper）。
- Mapper XML 放 `src/main/resources/mapper/**/*.xml`。
- 分页插件已在 `MybatisPlusConfig` 注册（MySQL 方言）。

## 部署

```bash
cd deploy
MYSQL_ROOT_PASSWORD=xxx REDIS_PASSWORD=yyy docker compose up -d --build
```

compose 会把 `server` 的数据库/Redis 地址指向容器内的 `mysql`、`redis`。
