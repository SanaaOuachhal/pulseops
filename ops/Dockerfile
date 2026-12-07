FROM maven:3.9.11-eclipse-temurin-17 AS build
WORKDIR /src
ENV MAVEN_OPTS=-Xmx512m
COPY pom.xml .
COPY pulseops-platform/pom.xml pulseops-platform/pom.xml
COPY payment-api/pom.xml payment-api/pom.xml
COPY fraud-check/pom.xml fraud-check/pom.xml
COPY ledger/pom.xml ledger/pom.xml
COPY pulseops-platform/src pulseops-platform/src
COPY payment-api/src payment-api/src
COPY fraud-check/src fraud-check/src
COPY ledger/src ledger/src
RUN --mount=type=cache,target=/root/.m2 mvn -B -DskipTests package

FROM eclipse-temurin:17-jre-jammy AS runtime
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 pulse \
    && useradd --system --uid 10001 --gid pulse --home-dir /app --shell /usr/sbin/nologin pulse \
    && mkdir -p /app /otel \
    && chown -R pulse:pulse /app /otel
ADD --chmod=644 https://repo1.maven.org/maven2/io/opentelemetry/javaagent/opentelemetry-javaagent/2.34.0/opentelemetry-javaagent-2.34.0.jar /otel/opentelemetry-javaagent.jar
ENV JAVA_TOOL_OPTIONS="-javaagent:/otel/opentelemetry-javaagent.jar -XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError"
WORKDIR /app

FROM runtime AS payment-api
COPY --from=build --chown=pulse:pulse /src/payment-api/target/payment-api.jar /app/app.jar
USER pulse
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

FROM runtime AS fraud-check
COPY --from=build --chown=pulse:pulse /src/fraud-check/target/fraud-check.jar /app/app.jar
USER pulse
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

FROM runtime AS ledger
COPY --from=build --chown=pulse:pulse /src/ledger/target/ledger.jar /app/app.jar
USER pulse
EXPOSE 8083
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

FROM node:22-alpine AS panel-build
WORKDIR /src
COPY chaos-panel/package.json chaos-panel/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY chaos-panel/ ./
RUN npm run build

FROM nginx:1.28-alpine AS chaos-panel
COPY chaos-panel/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=panel-build /src/dist /usr/share/nginx/html
EXPOSE 80
