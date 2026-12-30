# Colas de Batería y telemetría (ADR 0002): una por cada tópico del que consume. Los tópicos se declaran en
# los ficheros de sus productores. Nombres según docs/03-eventos/contratos-de-eventos.md#nombres-del-bus.

module "telemetria_adquisiciones" {
  source = "../modules/consumer-queue"

  consumer  = "telemetria"
  domain    = "adquisiciones"
  topic_arn = aws_sns_topic.adquisiciones_events.arn
}

module "telemetria_viajes" {
  source = "../modules/consumer-queue"

  consumer  = "telemetria"
  domain    = "viajes"
  topic_arn = aws_sns_topic.viajes_events.arn
}

module "telemetria_mantenimiento" {
  source = "../modules/consumer-queue"

  consumer  = "telemetria"
  domain    = "mantenimiento"
  topic_arn = aws_sns_topic.mantenimiento_events.arn
}

module "telemetria_recolocacion" {
  source = "../modules/consumer-queue"

  consumer  = "telemetria"
  domain    = "recolocacion"
  topic_arn = aws_sns_topic.recolocacion_events.arn
}
