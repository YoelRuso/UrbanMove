variable "consumer" {
  description = "Servicio que lee la cola, en kebab-case (por ejemplo inventario)."
  type        = string

  validation {
    condition     = can(regex("^[a-z0-9-]+$", var.consumer))
    error_message = "consumer solo admite minúsculas, cifras y guiones."
  }
}

variable "domain" {
  description = "Dominio productor del tópico (por ejemplo adquisiciones)."
  type        = string

  validation {
    condition     = can(regex("^[a-z0-9-]+$", var.domain))
    error_message = "domain solo admite minúsculas, cifras y guiones."
  }
}

variable "topic_arn" {
  description = "ARN del tópico SNS urbanmove-<dominio>-events al que se suscribe la cola."
  type        = string
}

variable "visibility_timeout_seconds" {
  description = "Tiempo de visibilidad. Sigue PENDIENTE en contratos-de-eventos.md; 30 s es el valor por defecto de SQS."
  type        = number
  default     = 30
}
