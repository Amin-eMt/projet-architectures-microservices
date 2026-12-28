FROM eclipse-temurin:21-jre
WORKDIR /app
COPY target/*.jar app.jar
EXPOSE 8059
ENTRYPOINT ["java", "-jar", "app.jar"]
