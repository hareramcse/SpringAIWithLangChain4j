# OpenJDK 25 — Eclipse Temurin (build from module root: spring-ai-research-assistant/)
FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /src
COPY . .
RUN apk add --no-cache maven \
    && mvn -q -pl research-app -am package -DskipTests

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
COPY --from=build /src/research-app/target/research-app-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]