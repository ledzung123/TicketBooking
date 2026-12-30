# Use preinstalled Maven so a clean build does not need to download the wrapper distribution.
FROM maven:3.9.16-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY .mvn/docker-settings.xml ./docker-settings.xml
COPY pom.xml ./
COPY src/main/ src/main/
RUN --mount=type=cache,target=/root/.m2 mvn -s docker-settings.xml -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=build /workspace/target/*.jar app.jar
ENV SPRING_PROFILES_ACTIVE=prod TZ=Asia/Ho_Chi_Minh JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50 -XX:ActiveProcessorCount=2"
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar"]
