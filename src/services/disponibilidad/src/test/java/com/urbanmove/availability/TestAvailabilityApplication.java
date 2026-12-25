package com.urbanmove.availability;

import org.springframework.boot.SpringApplication;

/** Arranca el servicio en local con un PostgreSQL de Testcontainers. */
public class TestAvailabilityApplication {

    public static void main(String[] args) {
        SpringApplication.from(AvailabilityApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
