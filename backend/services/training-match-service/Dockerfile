FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
ARG JAR_FILE=services/training-match-service/target/*.jar
COPY $JAR_FILE app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-Djava.security.egd=file:/dev/./urandom", "-jar", "app.jar"]
