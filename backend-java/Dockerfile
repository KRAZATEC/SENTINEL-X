FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /project
COPY pom.xml .
COPY src src
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp verify
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /project/target/foundation-*.jar service.jar
USER 10001
ENTRYPOINT ["java","-Xmx256m","-jar","service.jar"]
