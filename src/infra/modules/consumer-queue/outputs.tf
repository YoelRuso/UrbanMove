output "queue_url" {
  value = aws_sqs_queue.queue.id
}

output "queue_arn" {
  value = aws_sqs_queue.queue.arn
}

output "dlq_url" {
  value = aws_sqs_queue.dlq.id
}
