FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /workspace
COPY pom.xml ./
COPY code-leap-server/pom.xml code-leap-server/pom.xml
RUN mvn -B -pl code-leap-server -am dependency:go-offline
COPY code-leap-server/src code-leap-server/src
RUN mvn -B -pl code-leap-server -am verify

FROM eclipse-temurin:21-jre-jammy

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system codeleap \
    && useradd --system --gid codeleap --home-dir /app codeleap

WORKDIR /app
COPY --from=build --chown=codeleap:codeleap /workspace/code-leap-server/target/code-leap-server-*.jar app.jar

USER codeleap
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
