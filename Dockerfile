# ============================================================
# 多阶段构建：Stage1 Maven 编译打包 → Stage2 精简 JRE 运行
# 构建:  docker build -t stock-watcher:latest .
# 运行:  docker run -d -p 8806:8806 -v ./data:/app/data stock-watcher:latest
# ============================================================

# ---------- Stage 1: 构建 ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# 先复制 pom 单独拉依赖（利用 Docker 层缓存，依赖不变时秒级重建）
COPY pom.xml .
RUN mvn -B dependency:go-offline

# 再复制源码打包
COPY src ./src
RUN mvn -B package -DskipTests && \
    java -Djarmode=layertools -jar target/stock-watcher-1.0.0.jar extract --destination extracted

# ---------- Stage 2: 运行 ----------
FROM eclipse-temurin:17-jre
WORKDIR /app

# 时区必须为上海：@Scheduled 的 cron 全部依赖本地时间
ENV TZ=Asia/Shanghai
RUN apt-get update && apt-get install -y --no-install-recommends curl tzdata && \
    ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone && \
    rm -rf /var/lib/apt/lists/*

# 非 root 运行（企业安全规范）
RUN groupadd -r appuser && useradd -r -g appuser appuser && \
    mkdir -p /app/data && chown -R appuser:appuser /app
USER appuser

# 分层复制（依赖层在下、业务层在上，代码变更时只重建最后一层）
COPY --from=build /build/extracted/dependencies/ ./
COPY --from=build /build/extracted/spring-boot-loader/ ./
COPY --from=build /build/extracted/snapshot-dependencies/ ./
COPY --from=build /build/extracted/application/ ./

# 数据卷：评分样本 + 自学习权重持久化（容器重建不丢模型）
VOLUME ["/app/data"]

EXPOSE 8806

# 健康检查：actuator（默认暴露 health 端点）
HEALTHCHECK --interval=60s --timeout=5s --start-period=30s --retries=3 \
    CMD curl -sf http://localhost:8806/actuator/health || exit 1

ENTRYPOINT ["java", "-Duser.timezone=Asia/Shanghai", "org.springframework.boot.loader.launch.JarLauncher"]
