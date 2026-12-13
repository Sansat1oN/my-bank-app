FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2 sh mvnw -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre
COPY --from=build /workspace/notifications/target/notifications-1.0-SNAPSHOT.jar /app.jar
USER 10001:10001
EXPOSE 8085
ENTRYPOINT ["java", "-jar", "/app.jar"]
