# syntax=docker/dockerfile:1
# One Dockerfile for all four Spring Boot services:
#   docker build --build-arg MODULE=monitor-service -t straja/monitor-service .
# The build stage compiles every module once (shared BuildKit cache), the runtime stage picks one.

FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace
COPY . .
# Tests run in CI (./mvnw verify); the image build only packages.
RUN --mount=type=cache,target=/root/.m2 \
    sh ./mvnw -B -q -DskipTests package \
    && for module in gateway monitor-service incident-service intel-service; do \
         mkdir -p /tmp/jars/$module \
         && cp $module/target/$module-*.jar /tmp/jars/$module/application.jar \
         && java -Djarmode=tools -jar /tmp/jars/$module/application.jar extract --layers --destination /extracted/$module \
         || exit 1; \
       done

FROM eclipse-temurin:21-jre-alpine AS runtime
ARG MODULE
RUN addgroup -S -g 10001 straja && adduser -S -u 10001 -G straja straja
WORKDIR /app
# Layers ordered from least to most frequently changing.
COPY --from=build /extracted/${MODULE}/dependencies/ ./
COPY --from=build /extracted/${MODULE}/spring-boot-loader/ ./
COPY --from=build /extracted/${MODULE}/snapshot-dependencies/ ./
COPY --from=build /extracted/${MODULE}/application/ ./
USER 10001:10001
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "application.jar"]
