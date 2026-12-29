package com.urbanmove.acquisitions;

import org.springframework.boot.SpringApplication;

/** Arranca el servicio en local con un PostgreSQL de Testcontainers. */
public class TestAcquisitionsApplication {

    public static void main(String[] args) {
        SpringApplication.from(AcquisitionsApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
