# Lambda de detección de mantenimiento, sus colas y su tabla de estado
# (docs/04-lambdas/deteccion-de-mantenimiento.md). Como el resto de esta carpeta, solo para LocalStack.

locals {
  detection_topics = {
    viajes        = aws_sns_topic.viajes_events.arn
    incidencias   = aws_sns_topic.incidencias_events.arn
    mantenimiento = aws_sns_topic.mantenimiento_events.arn
  }
  detection_timeout = 30
}

module "deteccion" {
  source   = "../modules/consumer-queue"
  for_each = local.detection_topics

  consumer  = "deteccion"
  domain    = each.key
  topic_arn = each.value

  # AWS recomienda al menos seis veces el tiempo máximo de la Lambda que lee la cola.
  visibility_timeout_seconds = 6 * local.detection_timeout
}

# Lo que le ha pasado a cada recurso (viajes, tareas y vueltas), por orden de fecha. Caduca solo.
resource "aws_dynamodb_table" "detection_state" {
  name         = "deteccion-mantenimiento"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "resourceId"
  range_key    = "sk"

  attribute {
    name = "resourceId"
    type = "S"
  }

  attribute {
    name = "sk"
    type = "S"
  }

  ttl {
    attribute_name = "expiresAt"
    enabled        = true
  }
}

data "archive_file" "detection" {
  type        = "zip"
  source_file = "${path.module}/../../lambdas/deteccion-mantenimiento/handler.py"
  output_path = "${path.module}/.terraform/build/deteccion-mantenimiento.zip"
}

resource "aws_iam_role" "detection_lambda" {
  name = "detection-lambda"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "lambda.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

# Escribir en CloudWatch Logs. LocalStack no lo exige; AWS sí.
resource "aws_iam_role_policy_attachment" "detection_lambda_logs" {
  role       = aws_iam_role.detection_lambda.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSLambdaBasicExecutionRole"
}

resource "aws_iam_role_policy" "detection_lambda" {
  name = "detect-maintenance"
  role = aws_iam_role.detection_lambda.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect   = "Allow"
        Action   = ["dynamodb:PutItem", "dynamodb:Query"]
        Resource = aws_dynamodb_table.detection_state.arn
      },
      {
        Effect   = "Allow"
        Action   = "sns:Publish"
        Resource = aws_sns_topic.deteccion_events.arn
      },
      {
        Effect   = "Allow"
        Action   = ["sqs:ReceiveMessage", "sqs:DeleteMessage", "sqs:GetQueueAttributes"]
        Resource = [for queue in module.deteccion : queue.queue_arn]
      },
    ]
  })
}

resource "aws_lambda_function" "detection" {
  function_name    = "deteccion-mantenimiento"
  role             = aws_iam_role.detection_lambda.arn
  runtime          = var.lambda_runtime
  handler          = "handler.handler"
  filename         = data.archive_file.detection.output_path
  source_code_hash = data.archive_file.detection.output_base64sha256
  timeout          = local.detection_timeout

  environment {
    variables = {
      STATE_TABLE         = aws_dynamodb_table.detection_state.name
      DETECTION_TOPIC_ARN = aws_sns_topic.deteccion_events.arn
      # Umbrales: ver la ficha. Con Telemetría, ESTIMATE_BATTERY pasa a "false".
      ESTIMATE_BATTERY         = "true"
      BATTERY_DRAIN_PER_MINUTE = "1"
      LOW_BATTERY_PERCENT      = "20"
      MAX_RIDES_SINCE_REVIEW   = "50"
    }
  }
}

resource "aws_lambda_event_source_mapping" "detection" {
  for_each = module.deteccion

  event_source_arn        = each.value.queue_arn
  function_name           = aws_lambda_function.detection.arn
  batch_size              = 10
  function_response_types = ["ReportBatchItemFailures"]

  depends_on = [aws_iam_role_policy.detection_lambda]
}
