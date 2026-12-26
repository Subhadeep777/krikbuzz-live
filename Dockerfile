FROM eclipse-temurin:21-jdk AS build

WORKDIR /app

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./

RUN sed -i 's/\r$//' mvnw && chmod +x mvnw

COPY src/ src/

RUN ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre

WORKDIR /app

COPY --from=build /app/target/krikbuzz-live-0.0.1-SNAPSHOT.jar app.jar

ENV PORT=8080
EXPOSE 8080

USER 10001

ENTRYPOINT ["java", "-jar", "/app/app.jar"]