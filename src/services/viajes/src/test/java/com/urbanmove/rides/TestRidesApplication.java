package com.urbanmove.rides;

import org.springframework.boot.SpringApplication;

/** Arranca el servicio en local con un PostgreSQL de Testcontainers. */
public class TestRidesApplication {

    public static void main(String[] args) {
        SpringApplication.from(RidesApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
