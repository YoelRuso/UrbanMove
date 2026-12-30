package com.urbanmove.relocation;

import org.springframework.boot.SpringApplication;

/** Arranca el servicio en local con un PostgreSQL de Testcontainers. */
public class TestRelocationApplication {

    public static void main(String[] args) {
        SpringApplication.from(RelocationApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
