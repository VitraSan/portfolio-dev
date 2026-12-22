# O contexto é a raiz do repositório, por causa do pom pai: docker compose cuida disso.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /repo
COPY . .
# compile + jar + repackage, sem passar pela fase de testes, evita baixar os navegadores do Playwright
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -pl apps/rastreador compile jar:jar spring-boot:repackage

FROM eclipse-temurin:21-jre-alpine
RUN adduser -D app
USER app
COPY --from=build /repo/apps/rastreador/target/rastreador.jar /app.jar
EXPOSE 4300
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-jar", "/app.jar"]
