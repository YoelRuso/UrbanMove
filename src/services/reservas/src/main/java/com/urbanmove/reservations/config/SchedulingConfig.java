package com.urbanmove.reservations.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Activa las tareas programadas: el relay del outbox. Se apaga junto con él (los tests lo apagan). */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnBooleanProperty(name = "urbanmove.outbox.relay.enabled", matchIfMissing = true)
class SchedulingConfig {
}
