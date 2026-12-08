variable "localstack_endpoint" {
  description = "URL de LocalStack. Esta configuración solo se aplica contra LocalStack, nunca contra AWS."
  type        = string
  default     = "http://localhost:4566"
}

variable "reservations_base_url" {
  description = "URL de Reservas vista desde el contenedor de la Lambda. Por defecto, Reservas en el equipo."
  type        = string
  default     = "http://host.docker.internal:8080"
}

variable "lambda_runtime" {
  description = "Runtime de las Lambdas. Si LocalStack no ejecuta python3.14, usar python3.13."
  type        = string
  default     = "python3.14"
}
