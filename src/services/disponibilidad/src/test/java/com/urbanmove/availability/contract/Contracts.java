package com.urbanmove.availability.contract;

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
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Valida JSON contra los contratos compartidos de {@code src/contracts}: el OpenAPI de Disponibilidad y los
 * ejemplos de eventos. Lee los ficheros del repositorio, así que un cambio en el contrato que el servicio no
 * siga hace fallar los tests.
 */
public final class Contracts {

    /** Carpeta {@code src/contracts}, relativa a la del servicio (los tests se ejecutan desde ella). */
    static final Path ROOT = Path.of("../../contracts");
    static final String AVAILABILITY_API = "https://urbanmove.example/contracts/api/disponibilidad.openapi.json";

    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
            builder -> builder.schemas(Map.of(AVAILABILITY_API, openApiAsJson())));
    private static final ExecutionConfig FORMATS = ExecutionConfig.builder().formatAssertionsEnabled(true).build();

    private Contracts() {
    }

    /** Comprueba {@code json} contra {@code #/components/schemas/<name>} del OpenAPI de Disponibilidad. */
    public static void assertMatchesApiSchema(String name, String json) {
        Schema schema = REGISTRY.getSchema(SchemaLocation.of(AVAILABILITY_API + "#/components/schemas/" + name));
        List<Error> errors = schema.validate(json, InputFormat.JSON, ctx -> ctx.setExecutionConfig(FORMATS));
        assertThat(errors).as("%s contra %s", json, name).isEmpty();
    }

    /** El ejemplo de {@code src/contracts/events/examples/<eventType>.json}. */
    public static String eventExample(String eventType) {
        return read(ROOT.resolve("events/examples/" + eventType + ".json"));
    }

    private static String openApiAsJson() {
        // El OpenAPI está en YAML: se pasa a JSON para resolver punteros a sus esquemas.
        Object openApi = YAMLMapper.builder().build()
                .readValue(ROOT.resolve("api/disponibilidad.openapi.yaml").toFile(), Object.class);
        return JsonMapper.builder().build().writeValueAsString(openApi);
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer " + file.toAbsolutePath(), e);
        }
    }
}
