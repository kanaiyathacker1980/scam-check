FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src src
RUN mvn -q package -DskipTests

FROM eclipse-temurin:21-jre
COPY --from=build /app/target/scam-check-0.1.0.jar /app.jar
# Inside a container the web server in front is not on the same machine.
ENV SERVER_ADDRESS=0.0.0.0
USER nobody
EXPOSE 8095
ENTRYPOINT ["java", "-jar", "/app.jar"]
