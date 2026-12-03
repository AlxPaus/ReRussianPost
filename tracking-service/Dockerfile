FROM gradle:9.8.1-jdk21 AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/home/gradle/.gradle,sharing=locked \
    gradle :tracking-service:installDist --no-daemon --max-workers=2

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/build/tracking-service/install/tracking-service .
USER 10001:10001
EXPOSE 9090
ENTRYPOINT ["bin/tracking-service"]
