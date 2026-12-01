# syntax=docker/dockerfile:1

# ---- Build stage: compile and package the executable jar ----
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace

# Copy only what Maven needs to resolve dependencies first: this layer stays
# cached until the pom or the wrapper changes.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src/ src/
# Tests are not run here: they need Docker (Testcontainers). CI runs them.
RUN ./mvnw -B -q -DskipTests package \
    && cp target/ledger-api-*.jar app.jar

# ---- Runtime stage: JRE only, non-root user ----
FROM eclipse-temurin:25-jre
RUN groupadd --system app && useradd --system --gid app --no-create-home app
WORKDIR /app
COPY --from=build /workspace/app.jar app.jar
USER app
EXPOSE 8080
# Default JVM flags; the hosting platform can override them with its own JAVA_TOOL_OPTIONS.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["java", "-jar", "app.jar"]