# Etapa 1: compilar con el JDK completo
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# Primero solo lo que cambia poco: Maven y el pom.xml.
# Docker guarda esta capa en caché y no vuelve a descargar las
# dependencias mientras el pom.xml no cambie.
COPY mvnw pom.xml ./
COPY .mvn .mvn
# Quita los finales de línea de Windows (CRLF) y da permiso de ejecución
RUN sed -i 's/\r$//' mvnw .mvn/wrapper/maven-wrapper.properties && chmod +x mvnw && ./mvnw -q dependency:go-offline

# Después el código, que cambia a menudo
COPY src src
RUN ./mvnw -q package -DskipTests

# Etapa 2: imagen final, solo con el JRE y el jar
FROM eclipse-temurin:21-jre
WORKDIR /app
# No ejecutar la aplicación como root
RUN useradd --system app
USER app
COPY --from=build /app/target/*.jar app.jar
# El heap de Java se ajusta a la memoria que tenga el contenedor
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
