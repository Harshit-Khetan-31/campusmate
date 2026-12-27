# CampusMate backend image for Render (free web service).
# Build context = repository root (so the made-up sample-data/ ships inside the jar):
#   Render: Root Directory = (blank), Dockerfile Path = backend/Dockerfile, Docker Build Context = .
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app/backend
COPY backend/.mvn .mvn
COPY backend/mvnw backend/docker-mvn.sh backend/pom.xml ./
RUN chmod +x mvnw docker-mvn.sh && ./docker-mvn.sh dependency:go-offline
COPY sample-data /app/sample-data
COPY backend/src src
RUN ./docker-mvn.sh -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 campusmate
# Unpack the jar: loading classes from plain jars is faster, and the class archive below needs this layout.
COPY --from=build /app/backend/target/campusmate-0.0.1-SNAPSHOT.jar /tmp/campusmate.jar
RUN java -Djarmode=tools -jar /tmp/campusmate.jar extract --destination /app && mv campusmate.jar app.jar \
    && rm /tmp/campusmate.jar && chown -R campusmate /app
USER campusmate
# Render's free plan has about 0.1 CPU, so start-up work is what makes a sleeping server slow to answer.
# TieredStopAtLevel=1 = only the quick compiler. Heap settings fit the 512 MB instance.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1"
# Practice start: load the app once without a database (it exits before serving) and save the parsed classes in app.jsa,
# so the real start skips that work. The values here are placeholders, not secrets, and are not kept in the image settings.
RUN DATABASE_URL=jdbc:postgresql://localhost:1/none DB_USER=none DB_PASSWORD=none \
    JWT_SECRET=placeholder-for-the-practice-start-only-0000 \
    java $JAVA_OPTS -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh \
      -Dspring.flyway.enabled=false -Dspring.jpa.hibernate.ddl-auto=none \
      -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
      -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
      -jar app.jar \
    && test -s app.jsa
EXPOSE 8080
# If the archive can't be used, Java ignores it and starts the normal, slower way.
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -XX:SharedArchiveFile=app.jsa -jar app.jar"]
