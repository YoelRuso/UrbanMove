package com.urbanmove.incidents;

import org.springframework.boot.SpringApplication;

/** Arranca el servicio en local con un PostgreSQL de Testcontainers. */
public final class TestIncidentsApplication {

    private TestIncidentsApplication() {
    }

    public static void main(String[] args) {
        SpringApplication.from(IncidentsApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
