FROM gradle:9.8.1-jdk21 AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/home/gradle/.gradle,sharing=locked \
    gradle :app:installDist --no-daemon --max-workers=2

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/build/app/install/app .
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["bin/app"]
