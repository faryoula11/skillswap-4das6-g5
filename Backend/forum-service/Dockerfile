# Construire d'abord le jar : mvn clean package -DskipTests
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY target/forum-service-*.jar app.jar
EXPOSE 8086
ENTRYPOINT ["java", "-jar", "app.jar"]
