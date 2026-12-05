# Cola SQS de un consumidor suscrita al tópico SNS de un dominio productor, con su DLQ
# (ADR 0002). Nombres según docs/03-eventos/contratos-de-eventos.md#nombres-del-bus:
# <consumidor>-<dominio>-queue y <consumidor>-<dominio>-dlq.

terraform {
  required_version = "~> 1.16.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.0"
    }
  }
}

locals {
  base_name = "${var.consumer}-${var.domain}"
}

resource "aws_sqs_queue" "dlq" {
  name                      = "${local.base_name}-dlq"
  message_retention_seconds = 1209600 # 14 días, el máximo, para poder revisar los mensajes fallidos
}

resource "aws_sqs_queue" "queue" {
  name                       = "${local.base_name}-queue"
  visibility_timeout_seconds = var.visibility_timeout_seconds

  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.dlq.arn
    maxReceiveCount     = 3
  })
}

# Solo el tópico del dominio puede escribir en la cola.
resource "aws_sqs_queue_policy" "allow_topic" {
  queue_url = aws_sqs_queue.queue.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "sns.amazonaws.com" }
      Action    = "sqs:SendMessage"
      Resource  = aws_sqs_queue.queue.arn
      Condition = { ArnEquals = { "aws:SourceArn" = var.topic_arn } }
    }]
  })
}

# Entrega en bruto: el cuerpo del mensaje es directamente el sobre del evento.
resource "aws_sns_topic_subscription" "queue" {
  topic_arn            = var.topic_arn
  protocol             = "sqs"
  endpoint             = aws_sqs_queue.queue.arn
  raw_message_delivery = true
}
