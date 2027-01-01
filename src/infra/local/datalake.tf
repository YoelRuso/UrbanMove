# Data Lake en S3, las colas de la ingesta y su Lambda (docs/05-datos/data-lake.md y ADR 0006).
# Se suscribe a los tópicos que existen; al crear otro, se añade a local.ingestion_topics.

locals {
  ingestion_topics = {
    adquisiciones = aws_sns_topic.adquisiciones_events.arn
    demanda       = aws_sns_topic.demanda_events.arn
    deteccion     = aws_sns_topic.deteccion_events.arn
    identidad     = aws_sns_topic.identidad_events.arn
    incidencias   = aws_sns_topic.incidencias_events.arn
    mantenimiento = aws_sns_topic.mantenimiento_events.arn
    recolocacion  = aws_sns_topic.recolocacion_events.arn
    reservas      = aws_sns_topic.reservas_events.arn
    viajes        = aws_sns_topic.viajes_events.arn
  }
  ingestion_timeout = 30
}

resource "aws_s3_bucket" "datalake" {
  bucket = "urbanmove-datalake"
}

module "ingesta" {
  source   = "../modules/consumer-queue"
  for_each = local.ingestion_topics

  consumer  = "ingesta"
  domain    = each.key
  topic_arn = each.value

  # AWS recomienda al menos seis veces el tiempo máximo de la Lambda que lee la cola.
  visibility_timeout_seconds = 6 * local.ingestion_timeout
}

data "archive_file" "ingestion" {
  type        = "zip"
  output_path = "${path.module}/.terraform/build/ingesta-analitica.zip"

  dynamic "source" {
    for_each = toset(["handler.py", "schema.py"])
    content {
      filename = source.value
      content  = file("${path.module}/../../lambdas/ingesta-analitica/${source.value}")
    }
  }

  # Los contratos viajan con la función: valida contra los mismos ficheros que los servicios.
  dynamic "source" {
    for_each = fileset("${path.module}/../../contracts/events", "*.v*.json")
    content {
      filename = "schemas/${source.value}"
      content  = file("${path.module}/../../contracts/events/${source.value}")
    }
  }
}

resource "aws_iam_role" "ingestion_lambda" {
  name = "ingestion-lambda"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "lambda.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_role_policy" "ingestion_lambda" {
  name = "ingest-events"
  role = aws_iam_role.ingestion_lambda.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect   = "Allow"
        Action   = "s3:PutObject"
        Resource = "${aws_s3_bucket.datalake.arn}/*"
      },
      {
        Effect   = "Allow"
        Action   = ["sqs:ReceiveMessage", "sqs:DeleteMessage", "sqs:GetQueueAttributes"]
        Resource = [for queue in module.ingesta : queue.queue_arn]
      },
    ]
  })
}

resource "aws_lambda_function" "ingestion" {
  function_name    = "ingesta-analitica"
  role             = aws_iam_role.ingestion_lambda.arn
  runtime          = var.lambda_runtime
  handler          = "handler.handler"
  filename         = data.archive_file.ingestion.output_path
  source_code_hash = data.archive_file.ingestion.output_base64sha256
  timeout          = local.ingestion_timeout

  environment {
    variables = {
      DATALAKE_BUCKET = aws_s3_bucket.datalake.bucket
    }
  }
}

resource "aws_lambda_event_source_mapping" "ingestion" {
  for_each = module.ingesta

  event_source_arn        = each.value.queue_arn
  function_name           = aws_lambda_function.ingestion.arn
  batch_size              = 10
  function_response_types = ["ReportBatchItemFailures"]

  depends_on = [aws_iam_role_policy.ingestion_lambda]
}
