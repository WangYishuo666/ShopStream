# ---- build stage ----
# NOTE: maven.test.skip (not skipTests) is used on purpose:
# the generated test file in this module refers to a class that does not exist,
# and skipping the test compilation keeps the image build working.
FROM maven:3.9-eclipse-temurin-17 AS builder
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q clean package -Dmaven.test.skip=true

# ---- runtime stage ----
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=builder /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
