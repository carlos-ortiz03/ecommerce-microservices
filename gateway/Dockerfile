# syntax=docker/dockerfile:1
# Build from the repository root: docker compose build gateway
FROM amazoncorretto:21.0.13-alpine3.23 AS build
WORKDIR /build
COPY --parents mvnw .mvn pom.xml */pom.xml ./
COPY --parents observability/src/main gateway/src/main ./
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    ./mvnw -B -q -pl gateway -am package -Dmaven.test.skip=true
RUN mv gateway/target/gateway-*.jar app.jar && java -Djarmode=tools -jar app.jar extract --layers --destination extracted

FROM amazoncorretto:21.0.13-alpine3.23
WORKDIR /app
RUN adduser -S -u 1001 app
COPY --from=build /build/extracted/dependencies/ ./
COPY --from=build /build/extracted/spring-boot-loader/ ./
COPY --from=build /build/extracted/snapshot-dependencies/ ./
COPY --from=build /build/extracted/application/ ./
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-jar", "app.jar"]
