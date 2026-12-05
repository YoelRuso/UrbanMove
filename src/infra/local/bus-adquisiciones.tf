# Bus de Adquisiciones (ADR 0002): su tópico y las colas de los consumidores de VehiclePurchased.
# Los nombres siguen la convención acordada (docs/03-eventos/contratos-de-eventos.md#nombres-del-bus).
# Disponibilidad también consume este tópico: cuando se añada, basta otro módulo como el de Inventario.

resource "aws_sns_topic" "adquisiciones_events" {
  name = "urbanmove-adquisiciones-events"
}

module "inventario_adquisiciones" {
  source = "../modules/consumer-queue"

  consumer  = "inventario"
  domain    = "adquisiciones"
  topic_arn = aws_sns_topic.adquisiciones_events.arn
}

output "adquisiciones_topic_arn" {
  value = aws_sns_topic.adquisiciones_events.arn
}

output "inventario_adquisiciones_queue_url" {
  value = module.inventario_adquisiciones.queue_url
}

output "inventario_adquisiciones_dlq_url" {
  value = module.inventario_adquisiciones.dlq_url
}
