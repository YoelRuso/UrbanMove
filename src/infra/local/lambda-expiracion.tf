# Lambda de expiración de reservas y su programación cada minuto
# (docs/04-lambdas/expiracion-de-reservas.md). Como el resto de esta carpeta, solo para LocalStack.

data "archive_file" "expiration" {
  type        = "zip"
  source_file = "${path.module}/../../lambdas/expiracion-reservas/handler.py"
  output_path = "${path.module}/.terraform/build/expiracion-reservas.zip"
}

resource "aws_iam_role" "expiration_lambda" {
  name = "expiration-lambda"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "lambda.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

resource "aws_lambda_function" "expiration" {
  function_name    = "expiracion-reservas"
  role             = aws_iam_role.expiration_lambda.arn
  runtime          = var.lambda_runtime
  handler          = "handler.handler"
  filename         = data.archive_file.expiration.output_path
  source_code_hash = data.archive_file.expiration.output_base64sha256
  timeout          = 15

  environment {
    variables = {
      RESERVATIONS_BASE_URL = var.reservations_base_url
      DEV_AUTH_HEADERS      = "true" # perfil local; ver la ficha
    }
  }
}

# Sin reintentos: la ejecución del minuto siguiente recoge lo pendiente.
resource "aws_lambda_function_event_invoke_config" "expiration" {
  function_name          = aws_lambda_function.expiration.function_name
  maximum_retry_attempts = 0
}

resource "aws_iam_role" "expiration_scheduler" {
  name = "expiration-scheduler"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "scheduler.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_role_policy" "expiration_scheduler" {
  name = "invoke-expiration"
  role = aws_iam_role.expiration_scheduler.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = "lambda:InvokeFunction"
      Resource = aws_lambda_function.expiration.arn
    }]
  })
}

resource "aws_scheduler_schedule" "expiration" {
  name                = "expiracion-reservas"
  schedule_expression = "rate(1 minute)"

  flexible_time_window {
    mode = "OFF"
  }

  target {
    arn      = aws_lambda_function.expiration.arn
    role_arn = aws_iam_role.expiration_scheduler.arn

    retry_policy {
      maximum_retry_attempts = 0
    }
  }
}
