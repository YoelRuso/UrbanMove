package com.urbanmove.identity;

import org.springframework.boot.SpringApplication;

/** Arranca el servicio en local con un PostgreSQL de Testcontainers. */
public class TestIdentityApplication {

    public static void main(String[] args) {
        SpringApplication.from(IdentityApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
