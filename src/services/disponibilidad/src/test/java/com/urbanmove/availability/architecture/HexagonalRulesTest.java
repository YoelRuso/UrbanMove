package com.urbanmove.availability.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Comprueba la regla principal de la arquitectura hexagonal: dominio y aplicación no dependen de
 * frameworks ni de los adaptadores. Lee el código fuente para no añadir dependencias.
 */
class HexagonalRulesTest {

    private static final Path ROOT = Path.of("src/main/java/com/urbanmove/availability");
    private static final List<String> FORBIDDEN = List.of(
            "import org.springframework", "import jakarta.", "import tools.jackson", "import software.amazon",
            "import com.urbanmove.availability.adapter", "import com.urbanmove.availability.config");

    @Test
    void domainAndApplicationArePureJava() throws IOException {
        for (String layer : List.of("domain", "application")) {
            for (Path file : javaFiles(layer)) {
                String code = Files.readString(file);
                assertThat(FORBIDDEN).as(file.toString()).noneMatch(code::contains);
            }
        }
    }

    @Test
    void domainDoesNotDependOnApplication() throws IOException {
        for (Path file : javaFiles("domain")) {
            assertThat(Files.readString(file)).as(file.toString())
                    .doesNotContain("import com.urbanmove.availability.application");
        }
    }

    private static List<Path> javaFiles(String layer) throws IOException {
        try (Stream<Path> files = Files.walk(ROOT.resolve(layer))) {
            return files.filter(f -> f.toString().endsWith(".java")).toList();
        }
    }
}
