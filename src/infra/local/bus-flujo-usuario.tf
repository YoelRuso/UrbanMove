# Bus del flujo de usuario (ADR 0002): tópicos de Reservas y Viajes y las colas de quienes consumen
# sus eventos. Nombres según docs/03-eventos/contratos-de-eventos.md#nombres-del-bus.

resource "aws_sns_topic" "reservas_events" {
  name = "urbanmove-reservas-events"
}

resource "aws_sns_topic" "viajes_events" {
  name = "urbanmove-viajes-events"
}

module "disponibilidad_reservas" {
  source = "../modules/consumer-queue"

  consumer  = "disponibilidad"
  domain    = "reservas"
  topic_arn = aws_sns_topic.reservas_events.arn
}

module "disponibilidad_viajes" {
  source = "../modules/consumer-queue"

  consumer  = "disponibilidad"
  domain    = "viajes"
  topic_arn = aws_sns_topic.viajes_events.arn
}

module "disponibilidad_adquisiciones" {
  source = "../modules/consumer-queue"

  consumer  = "disponibilidad"
  domain    = "adquisiciones"
  topic_arn = aws_sns_topic.adquisiciones_events.arn
}

module "reservas_viajes" {
  source = "../modules/consumer-queue"

  consumer  = "reservas"
  domain    = "viajes"
  topic_arn = aws_sns_topic.viajes_events.arn
}
