# Spike provisional: bus de eventos de Reservas en LocalStack según la propuesta del ADR 0002
# (SNS + SQS con DLQ), que aún no está aceptada. Los nombres son provisionales.

terraform {
  required_version = "~> 1.16.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.0"
    }
    archive = {
      source  = "hashicorp/archive"
      version = "~> 2.0"
    }
  }
}

provider "aws" {
  region                      = "us-east-1"
  access_key                  = "test" # LocalStack no valida credenciales
  secret_key                  = "test"
  skip_credentials_validation = true
  skip_metadata_api_check     = true
  skip_requesting_account_id  = true
  s3_use_path_style           = true

  endpoints {
    dynamodb  = var.localstack_endpoint
    iam       = var.localstack_endpoint
    lambda    = var.localstack_endpoint
    s3        = var.localstack_endpoint
    scheduler = var.localstack_endpoint
    sns       = var.localstack_endpoint
    sqs       = var.localstack_endpoint
    sts       = var.localstack_endpoint
  }
}

resource "aws_sns_topic" "reservations_events" {
  name = "reservations-events"
}

resource "aws_sqs_queue" "reservations_events_dlq" {
  name                      = "reservations-events-dlq"
  message_retention_seconds = 1209600
}

# Cola de ejemplo de un consumidor (p. ej. Historial) suscrita al tópico de Reservas.
resource "aws_sqs_queue" "reservations_events" {
  name                       = "reservations-events-consumer"
  visibility_timeout_seconds = 30

  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.reservations_events_dlq.arn
    maxReceiveCount     = 3
  })
}

resource "aws_sqs_queue_policy" "allow_sns" {
  queue_url = aws_sqs_queue.reservations_events.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "sns.amazonaws.com" }
      Action    = "sqs:SendMessage"
      Resource  = aws_sqs_queue.reservations_events.arn
      Condition = { ArnEquals = { "aws:SourceArn" = aws_sns_topic.reservations_events.arn } }
    }]
  })
}

resource "aws_sns_topic_subscription" "reservations_to_queue" {
  topic_arn            = aws_sns_topic.reservations_events.arn
  protocol             = "sqs"
  endpoint             = aws_sqs_queue.reservations_events.arn
  raw_message_delivery = true
}
