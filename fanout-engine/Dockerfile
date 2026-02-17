# ---------- Build stage ----------
FROM maven:3.9.6-eclipse-temurin-21 AS builder

WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline

COPY src ./src
RUN mvn clean package -DskipTests

# ---------- Runtime stage ----------
FROM eclipse-temurin:21-jre

WORKDIR /app

COPY --from=builder /app/target/fanout-engine-1.0-SNAPSHOT.jar app.jar
COPY src/main/resources/application.yaml application.yaml

ENTRYPOINT ["java", "-Xmx512m", "-jar", "app.jar"]

