# syntax=docker/dockerfile:1
# 单体镜像：前端构建产物打进 Spring Boot jar，由应用直接托管（前面可再挂 Nginx 做 HTTPS）。

FROM node:18-alpine AS web
WORKDIR /build/web
COPY web/package.json web/package-lock.json ./
RUN npm ci
COPY web/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-8 AS build
WORKDIR /build
COPY pom.xml ./
COPY src ./src
COPY --from=web /build/web/dist ./web/dist
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -Pweb -Dweb.skipNpm=true -DskipTests package \
    && cp target/permit-*.jar /build/app.jar

FROM eclipse-temurin:8-jre
ENV TZ=Asia/Shanghai \
    LANG=C.UTF-8 \
    SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-Xms256m -Xmx512m -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai"
RUN groupadd -r permit && useradd -r -g permit -d /app permit \
    && mkdir -p /app/logs && chown -R permit:permit /app
WORKDIR /app
COPY --from=build --chown=permit:permit /build/app.jar /app/app.jar
USER permit
EXPOSE 18080
HEALTHCHECK --interval=15s --timeout=3s --start-period=90s --retries=5 \
    CMD curl -fsS http://127.0.0.1:18080/actuator/health || wget -qO- http://127.0.0.1:18080/actuator/health || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
