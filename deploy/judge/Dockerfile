FROM debian:13-slim

ENV DEBIAN_FRONTEND=noninteractive LANG=C.UTF-8 LC_ALL=C.UTF-8

RUN apt-get update \
    && apt-get install -y --no-install-recommends \
       g++ python3 openjdk-21-jdk-headless nodejs rustc \
    && rm -rf /var/lib/apt/lists/*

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
