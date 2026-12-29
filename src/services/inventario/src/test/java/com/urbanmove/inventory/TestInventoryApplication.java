package com.urbanmove.inventory;

import org.springframework.boot.SpringApplication;

/** Arranca el servicio en local con un PostgreSQL de Testcontainers. */
public class TestInventoryApplication {

    public static void main(String[] args) {
        SpringApplication.from(InventoryApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
