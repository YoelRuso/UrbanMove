# Lambda de recolocación: se ejecuta al escribir el data mart de demanda en el Data Lake
# (docs/04-lambdas/recolocacion.md). Como el resto de esta carpeta, solo para LocalStack.

locals {
  demand_mart_prefix = "curated/domain=demand/"
}

data "archive_file" "relocation" {
  type        = "zip"
  source_file = "${path.module}/../../lambdas/recolocacion/handler.py"
  output_path = "${path.module}/.terraform/build/recolocacion.zip"
}

# Una invocación que falla tres veces deja aquí el aviso de S3, para poder repetirla.
resource "aws_sqs_queue" "relocation_lambda_dlq" {
  name                      = "lambda-recolocacion-dlq"
  message_retention_seconds = 1209600
}

resource "aws_iam_role" "relocation_lambda" {
  name = "relocation-lambda"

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
resource "aws_iam_role_policy_attachment" "relocation_lambda_logs" {
  role       = aws_iam_role.relocation_lambda.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSLambdaBasicExecutionRole"
}

resource "aws_iam_role_policy" "relocation_lambda" {
  name = "detect-demand-hotspots"
  role = aws_iam_role.relocation_lambda.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect   = "Allow"
        Action   = "s3:GetObject"
        Resource = "${aws_s3_bucket.datalake.arn}/${local.demand_mart_prefix}*"
      },
      {
        Effect   = "Allow"
        Action   = "sns:Publish"
        Resource = aws_sns_topic.demanda_events.arn
      },
      {
        Effect   = "Allow"
        Action   = "sqs:SendMessage"
        Resource = aws_sqs_queue.relocation_lambda_dlq.arn
      },
    ]
  })
}

resource "aws_lambda_function" "relocation" {
  function_name    = "recolocacion"
  role             = aws_iam_role.relocation_lambda.arn
  runtime          = var.lambda_runtime
  handler          = "handler.handler"
  filename         = data.archive_file.relocation.output_path
  source_code_hash = data.archive_file.relocation.output_base64sha256
  timeout          = 30

  dead_letter_config {
    target_arn = aws_sqs_queue.relocation_lambda_dlq.arn
  }

  environment {
    variables = {
      DEMAND_TOPIC_ARN = aws_sns_topic.demanda_events.arn
      # Regla de §8.3: menos de 3 disponibles y más de 10 peticiones en la ventana. Se repone hasta 5.
      MIN_AVAILABLE    = "3"
      MIN_DEMAND       = "10"
      TARGET_AVAILABLE = "5"
    }
  }

  depends_on = [aws_iam_role_policy.relocation_lambda]
}

resource "aws_lambda_permission" "datalake_invokes_relocation" {
  statement_id  = "AllowDatalake"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.relocation.function_name
  principal     = "s3.amazonaws.com"
  source_arn    = aws_s3_bucket.datalake.arn
}

# Un bucket solo admite un recurso de este tipo: si otra Lambda necesita avisos del Data Lake, se añade aquí.
resource "aws_s3_bucket_notification" "datalake" {
  bucket = aws_s3_bucket.datalake.id

  lambda_function {
    lambda_function_arn = aws_lambda_function.relocation.arn
    events              = ["s3:ObjectCreated:*"]
    # S3 compara el filtro con la clave codificada como URL: con un "=" sin codificar nunca coincide.
    filter_prefix = replace(local.demand_mart_prefix, "=", "%3D")
    filter_suffix = ".json"
  }

  depends_on = [aws_lambda_permission.datalake_invokes_relocation]
}
