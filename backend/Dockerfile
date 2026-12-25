# ── Stage 1: build ────────────────────────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /app

# Cache de dependências: copia pom primeiro, baixa deps offline
COPY pom.xml .
RUN mvn -q -DskipTests dependency:go-offline

# Copia fontes e compila (skipTests: banco não está disponível no build)
COPY src ./src
RUN mvn -q -DskipTests package

# Fora do jar único as classes carregam mais rápido
RUN java -Djarmode=tools -jar target/*.jar extract --destination /extracted && mv /extracted/*.jar /extracted/app.jar

# ── Stage 2: runtime ──────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

COPY --from=build /extracted/ ./

EXPOSE 8080

# Uma mesa, um usuário: iniciar rápido vale mais que o pico de desempenho
ENTRYPOINT ["java", "-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC", "-jar", "/app/app.jar"]
