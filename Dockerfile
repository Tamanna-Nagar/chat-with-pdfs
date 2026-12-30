# ---------- Stage 1: build the jar ----------
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app

# copy only the dependency list first, so the slow download is cached
COPY pom.xml .
RUN mvn -q dependency:go-offline

# now copy the source code (this changes often)
COPY src ./src
RUN mvn -q package -DskipTests



# ---------- Stage 2: the small image we ship ----------
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]