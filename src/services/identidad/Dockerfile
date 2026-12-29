# Imagen del servicio Identidad. Construir desde esta carpeta: docker build -t urbanmove/identidad .
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY src src
RUN ./mvnw -q -B -DskipTests package

FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd --system --no-create-home identidad
COPY --from=build /app/target/identidad-*.jar app.jar
USER identidad
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]
