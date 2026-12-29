package com.urbanmove.incidents;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// Spring necesita instanciar la clase de configuración.
@SuppressWarnings("PMD.UseUtilityClass")
@SpringBootApplication
public class IncidentsApplication {

    public static void main(String[] args) {
        SpringApplication.run(IncidentsApplication.class, args);
    }
}
