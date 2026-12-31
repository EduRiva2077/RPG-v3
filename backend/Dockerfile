# ── Stage 1: build ────────────────────────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /app

# As dependências ficam no cache do Docker: mudar o código ou o pom não baixa tudo de novo
COPY pom.xml .
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -q -DskipTests package

# Fora do jar único as classes carregam mais rápido
RUN java -Djarmode=tools -jar target/*.jar extract --destination /extracted && mv /extracted/*.jar /extracted/app.jar

# ── Stage 2: runtime ──────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

COPY --from=build /extracted/ ./

# Uma partida de ensaio, sem banco, guarda as classes já lidas: as próximas começam daí em vez de reler tudo.
# O arquivo só vale para esta mesma JVM e coletor; se não servir, o Java o ignora e inicia do jeito comum.
RUN RULES_DIR=/rules java -XX:ArchiveClassesAtExit=app.jsa -XX:TieredStopAtLevel=1 -XX:+UseSerialGC \
      -Dspring.context.exit=onRefresh -Dspring.flyway.enabled=false -Dspring.jpa.hibernate.ddl-auto=none \
      -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false -jar app.jar > /dev/null

EXPOSE 8080

# Uma mesa, um usuário: iniciar rápido e caber em 8 GB valem mais que o pico de desempenho
ENV JAVA_HEAP=256m
ENTRYPOINT ["sh", "-c", "exec java -XX:SharedArchiveFile=/app/app.jsa -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -Xmx$JAVA_HEAP -Xss512k -XX:MinHeapFreeRatio=10 -XX:MaxHeapFreeRatio=25 -XX:+ExitOnOutOfMemoryError -jar /app/app.jar"]
