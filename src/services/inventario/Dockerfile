# Imagen del servicio de Inventario de recursos. La construye el pipeline en cada PR (§10).
# Construcción en dos etapas: la primera compila con el JDK y la segunda solo lleva el JRE y la aplicación.

FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
# Primero solo el pom y el wrapper, para que la capa de dependencias se reutilice entre construcciones.
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -B -q dependency:go-offline
COPY src src
# Los tests ya los ejecuta el pipeline con Testcontainers; aquí solo se empaqueta.
RUN ./mvnw -B -q -DskipTests package \
    && java -Djarmode=tools -jar target/inventario-*.jar extract --layers --launcher --destination target/extracted

FROM eclipse-temurin:25-jre
WORKDIR /app
# Usuario sin privilegios: el proceso no corre como root.
RUN groupadd --system --gid 10001 app && useradd --system --uid 10001 --gid app app
COPY --from=build /workspace/target/extracted/dependencies/ ./
COPY --from=build /workspace/target/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/target/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/target/extracted/application/ ./
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
