FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY sacompay-chat-service/pom.xml ./pom.xml
RUN mvn -B dependency:go-offline
COPY sacompay-chat-service/src ./src
COPY contracts/chat-service.openapi.json /contracts/chat-service.openapi.json
RUN mvn -B package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN mkdir -p /app/tmp-images && chown -R 10001:10001 /app
COPY --from=build /build/target/sacompay-chat-service-0.1.0.jar /app/chat-service.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/chat-service.jar"]
