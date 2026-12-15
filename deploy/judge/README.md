# go-judge 判题镜像

五种语言都装在 judge 容器里，Spring Boot 容器不装编译器。官方 `criyle/go-judge` 镜像过于精简，因此用 Debian 基础镜像加 go-judge 二进制自建。

## 目录

```
deploy/judge/
├── Dockerfile
├── README.md
└── bin/
    ├── go-judge-amd64
    └── go-judge-arm64
```

二进制取自 [go-judge Releases](https://github.com/criyle/go-judge/releases)，按架构重命名。暂时也可用参考项目的 `Sandbox-amd64` / `Sandbox-arm64`。

## Dockerfile

```dockerfile
FROM debian:13-slim

ENV DEBIAN_FRONTEND=noninteractive LANG=C.UTF-8 LC_ALL=C.UTF-8

# C++、Python、Java、Node、Rust；jar 在 JDK 内
RUN apt-get update \
 && apt-get install -y --no-install-recommends \
      g++ python3 openjdk-21-jdk-headless nodejs rustc \
 && rm -rf /var/lib/apt/lists/*

# Debian 的 java.security 在 /etc，go-judge 沙盒不挂 /etc；复制到 JDK 自己的 conf 下
RUN JDK_HOME="$(dirname "$(dirname "$(readlink -f /usr/bin/javac)")")" \
 && rm -rf "$JDK_HOME/conf/security" \
 && cp -a /etc/java-21-openjdk/security "$JDK_HOME/conf/security"

ARG TARGETARCH
COPY bin/go-judge-${TARGETARCH} /judge/go-judge
COPY entrypoint.sh /judge/entrypoint.sh
RUN chmod 755 /judge/go-judge /judge/entrypoint.sh

WORKDIR /judge
EXPOSE 5050
ENTRYPOINT ["/judge/entrypoint.sh"]
```

## docker compose

在 `deploy/docker-compose.yml` 增加：

```yaml
  judge:
    build: ./judge
    privileged: true
    restart: unless-stopped
    environment:
      JUDGE_AUTH_TOKEN: ${JUDGE_AUTH_TOKEN:?JUDGE_AUTH_TOKEN must be set}
    expose:
      - "5050"
```

Spring Boot 配置 `JUDGE_URL=http://judge:5050` 和相同的 `JUDGE_AUTH_TOKEN`。生产环境不映射 5050；Spring Boot 在宿主机调试时才加 `127.0.0.1:5050:5050`。

## 安全隔离

go-judge 默认不启用认证。必须同时做两层防护：

1. 使用随机 Token 启动 `-auth-token`，Spring Boot 通过 `Authorization: Bearer <token>` 访问；
2. 用云安全组、主机防火墙或容器内部网络限制访问，只允许后端服务器访问判题机的 5050 端口。

不要把 5050 直接暴露到公网。外部访问者可以绕过平台的登录、提交频率和队列限制，直接占用沙盒，导致正常提交超时、内存超限或 `SE`。`/version`、`/config` 和 `/run` 都应处于同一隔离边界内。

## 构建与检查

```bash
cd deploy
docker compose build judge
docker compose up -d judge

docker run --rm --entrypoint bash code-leap-judge:local -lc '
g++ --version | head -1; javac -version; python3 --version;
rustc --version; node --version; command -v jar'
```

启动后用最小 `/run` 请求提交一段 C++ 代码，确认能编译运行、标准输出正常。

## 注意

- go-judge 依赖 Linux cgroup，judge 容器必须 `privileged: true`；
- 只给 judge 容器特权，不要把 Spring Boot 容器也设成特权；
- 构建时 `TARGETARCH` 由 BuildKit 自动提供（amd64 / arm64），旧 Docker 需加 `DOCKER_BUILDKIT=1`；
- 测试用例不挂载进 judge 容器，由 Spring Boot 内联发送。
- 若使用远程判题机，云防火墙必须只放行平台后端出口 IP，不能仅依赖 URL 或 Token 隐藏。
