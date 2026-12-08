# Private, disposable integration environment; not a production deployment.
FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /source
COPY backend/ ./
RUN ./mvnw -B -DskipTests package && cp target/campusride-backend-0.0.1-SNAPSHOT.jar /campusride.jar

FROM eclipse-temurin:21-jre-jammy AS jre
FROM postgres:17-bookworm
RUN apt-get update && apt-get install -y --no-install-recommends python3 ca-certificates && rm -rf /var/lib/apt/lists/*
COPY --from=jre /opt/java/openjdk /opt/java/openjdk
COPY --from=build /campusride.jar /opt/campusride/app.jar
COPY infrastructure/staging/ /opt/campusride/staging/
COPY tools/database/bootstrap-local-*.sql /opt/campusride/db/
ENV PATH="/opt/java/openjdk/bin:${PATH}" PORT=10000
USER postgres
EXPOSE 10000
ENTRYPOINT ["bash","/opt/campusride/staging/run.sh"]
