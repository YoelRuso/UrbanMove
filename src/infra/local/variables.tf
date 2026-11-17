variable "localstack_endpoint" {
  description = "URL de LocalStack. Esta configuración solo se aplica contra LocalStack, nunca contra AWS."
  type        = string
  default     = "http://localhost:4566"
}
