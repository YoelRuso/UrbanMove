# Proveedores de la infraestructura local. Todo se crea en LocalStack, nunca en AWS. El bus (ADR 0002), el Data
# Lake y las Lambdas están en los demás ficheros de esta carpeta.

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
