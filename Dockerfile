FROM maven:3.9.6-eclipse-temurin-21 AS build
WORKDIR /app
COPY . .
RUN mvn clean package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
# Run as an ordinary user. /app/uploads belongs to it, so a volume mounted there starts writable.
RUN addgroup -S hashtagcms && adduser -S -G hashtagcms hashtagcms \
    && mkdir -p /app/uploads && chown -R hashtagcms:hashtagcms /app
COPY --from=build --chown=hashtagcms:hashtagcms /app/hashtagcms-app/target/*.jar app.jar
USER hashtagcms
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
