FROM maven:3.9.12-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./pom.xml
COPY common-library ./common-library
COPY services ./services
RUN mvn -B -q -pl services/training-match-service -am -DskipTests package

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S academy && adduser -S -G academy academy
WORKDIR /app
COPY --from=build /workspace/services/training-match-service/target/*-SNAPSHOT.jar app.jar
USER academy
ENV SERVER_PORT=8080
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
