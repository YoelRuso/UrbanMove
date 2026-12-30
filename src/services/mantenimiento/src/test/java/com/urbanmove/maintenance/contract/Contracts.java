package com.urbanmove.maintenance.contract;

import com.networknt.schema.Error;
import com.networknt.schema.ExecutionConfig;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Valida JSON contra los contratos compartidos de {@code src/contracts}: los JSON Schema de los eventos y
 * los esquemas del OpenAPI del servicio (OpenAPI 3.1 usa JSON Schema 2020-12). Lee los ficheros del
 * repositorio, así que un cambio en el contrato que el servicio no siga hace fallar los tests.
 */
public final class Contracts {

    /** Carpeta {@code src/contracts}, relativa a la del servicio (los tests se ejecutan desde ella). */
    static final Path ROOT = Path.of("../../contracts");
    static final String EVENTS = "https://urbanmove.example/contracts/events/";
    static final String API = "https://urbanmove.example/contracts/api/mantenimiento.openapi.json";

    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
            builder -> builder.schemas(loadSchemas()));
    private static final ExecutionConfig FORMATS = ExecutionConfig.builder().formatAssertionsEnabled(true).build();

    private Contracts() {
    }

    /** Comprueba que {@code json} es un evento válido de tipo {@code eventType} en su versión 1. */
    public static void assertValidEvent(String eventType, String json) {
        assertValid(SchemaLocation.of(EVENTS + eventType + ".v1.json"), json);
    }

    /** Comprueba {@code json} contra {@code #/components/schemas/<name>} del OpenAPI del servicio. */
    public static void assertMatchesApiSchema(String name, String json) {
        assertValid(SchemaLocation.of(API + "#/components/schemas/" + name), json);
    }

    /** Comprueba {@code json} contra un esquema del OpenAPI del servicio dado por su puntero JSON. */
    public static void assertMatchesApiPointer(String pointer, String json) {
        assertValid(SchemaLocation.of(API + "#" + pointer), json);
    }

    /** El evento de ejemplo de {@code src/contracts/events/examples}. */
    public static String eventExample(String eventType) {
        try {
            return Files.readString(ROOT.resolve("events/examples/" + eventType + ".json"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void assertValid(SchemaLocation location, String json) {
        Schema schema = REGISTRY.getSchema(location);
        List<Error> errors = schema.validate(json, InputFormat.JSON, ctx -> ctx.setExecutionConfig(FORMATS));
        assertThat(errors).as("%s contra %s", json, location).isEmpty();
    }

    private static Map<String, String> loadSchemas() {
        Map<String, String> schemas = new HashMap<>();
        try (Stream<Path> files = Files.list(ROOT.resolve("events"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".v1.json")).toList()) {
                schemas.put(EVENTS + file.getFileName(), Files.readString(file));
            }
            // El OpenAPI está en YAML: se pasa a JSON para resolver punteros a sus esquemas.
            Object openApi = YAMLMapper.builder().build()
                    .readValue(ROOT.resolve("api/mantenimiento.openapi.yaml").toFile(), Object.class);
            schemas.put(API, JsonMapper.builder().build().writeValueAsString(openApi));
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudieron leer los contratos de " + ROOT.toAbsolutePath(), e);
        }
        return schemas;
    }
}
