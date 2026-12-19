FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw mvnw.cmd pom.xml ./
COPY harness-spi/pom.xml harness-spi/pom.xml
COPY harness-kernel/pom.xml harness-kernel/pom.xml
COPY harness-plugins/pom.xml harness-plugins/pom.xml
COPY harness-server/pom.xml harness-server/pom.xml
RUN ./mvnw -DskipTests dependency:go-offline
COPY harness-spi harness-spi
COPY harness-kernel harness-kernel
COPY harness-plugins harness-plugins
COPY harness-server harness-server
RUN ./mvnw -Dmaven.test.skip=true package

FROM eclipse-temurin:17-jre AS runtime
WORKDIR /app
ENV SPRING_PROFILES_ACTIVE=docker \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0"
RUN apt-get update && apt-get install -y --no-install-recommends curl \
 && rm -rf /var/lib/apt/lists/*
COPY --from=build /workspace/harness-server/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
