# Bus de los servicios de operaciones (ADR 0002): sus tópicos y las colas de quienes ya consumen de ellos.

resource "aws_sns_topic" "identidad_events" {
  name = "urbanmove-identidad-events"
}

resource "aws_sns_topic" "mantenimiento_events" {
  name = "urbanmove-mantenimiento-events"
}

resource "aws_sns_topic" "recolocacion_events" {
  name = "urbanmove-recolocacion-events"
}

resource "aws_sns_topic" "incidencias_events" {
  name = "urbanmove-incidencias-events"
}

# Los dos siguientes los publican las Lambdas de detección y de recolocación.
resource "aws_sns_topic" "deteccion_events" {
  name = "urbanmove-deteccion-events"
}

resource "aws_sns_topic" "demanda_events" {
  name = "urbanmove-demanda-events"
}

module "mantenimiento_deteccion" {
  source = "../modules/consumer-queue"

  consumer  = "mantenimiento"
  domain    = "deteccion"
  topic_arn = aws_sns_topic.deteccion_events.arn
}

module "recolocacion_demanda" {
  source = "../modules/consumer-queue"

  consumer  = "recolocacion"
  domain    = "demanda"
  topic_arn = aws_sns_topic.demanda_events.arn
}

module "disponibilidad_mantenimiento" {
  source = "../modules/consumer-queue"

  consumer  = "disponibilidad"
  domain    = "mantenimiento"
  topic_arn = aws_sns_topic.mantenimiento_events.arn
}

module "disponibilidad_deteccion" {
  source = "../modules/consumer-queue"

  consumer  = "disponibilidad"
  domain    = "deteccion"
  topic_arn = aws_sns_topic.deteccion_events.arn
}

module "disponibilidad_recolocacion" {
  source = "../modules/consumer-queue"

  consumer  = "disponibilidad"
  domain    = "recolocacion"
  topic_arn = aws_sns_topic.recolocacion_events.arn
}
