# CampusMate backend image for Render (free web service).
# Build context = repository root (so the made-up sample-data/ ships inside the jar):
#   Render: Root Directory = (blank), Dockerfile Path = backend/Dockerfile, Docker Build Context = .
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app/backend
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml ./
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY sample-data /app/sample-data
COPY backend/src src
RUN ./mvnw -q -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 campusmate
COPY --from=build /app/backend/target/campusmate-0.0.1-SNAPSHOT.jar app.jar
USER campusmate
# Small heap settings that fit Render's free 512 MB instance.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
