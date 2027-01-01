package com.urbanmove.maintenance;

import org.springframework.boot.SpringApplication;

/** Arranca el servicio en local con un PostgreSQL de Testcontainers. */
public class TestMaintenanceApplication {

    public static void main(String[] args) {
        SpringApplication.from(MaintenanceApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
