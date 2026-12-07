# Back-end de la biblioteca (Spring Boot 3.5, Java 21).
#
# Construir (desde la carpeta biblioteca/):
#   docker build -t biblioteca-backend .
# Ejecutar (las variables se describen en DESPLIEGUE.md):
#   docker run -d --name biblioteca-backend -p 8080:8080 \
#     -e DB_URL=... -e DB_USUARIO=... -e DB_CLAVE=... -e JWT_SECRETO=... \
#     -e ADMIN_EMAIL=... -e ADMIN_CLAVE=... -e CORS_ORIGENES=... biblioteca-backend

# ---- Etapa 1: compilar el JAR ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Primero solo el pom: las dependencias quedan en caché mientras el pom no cambie.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q -DskipTests package

# ---- Etapa 2: imagen final, solo con el JRE ----
FROM eclipse-temurin:21-jre
WORKDIR /app

# Usuario sin privilegios: la aplicación no corre como root.
RUN groupadd --system biblioteca && useradd --system --gid biblioteca --no-create-home biblioteca

COPY --from=build /app/target/biblioteca-*.jar /app/biblioteca.jar
RUN chown biblioteca:biblioteca /app/biblioteca.jar

USER biblioteca

ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/biblioteca.jar"]
