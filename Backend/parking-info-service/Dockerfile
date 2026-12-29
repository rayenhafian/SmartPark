# SmartPark - image Docker (chapitre 9). Build : docker build -t smartpark/parking-info-service:1.0 .
# ---------- Étape 1 : compilation (pas besoin de Maven sur le PC) ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

# ---------- Étape 2 : image d'exécution légère (Java 17, JRE seul) ----------
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
