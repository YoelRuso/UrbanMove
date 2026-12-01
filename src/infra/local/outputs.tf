output "reservations_topic_arn" {
  value = aws_sns_topic.reservations_events.arn
}

output "reservations_queue_url" {
  value = aws_sqs_queue.reservations_events.id
}

output "reservations_dlq_url" {
  value = aws_sqs_queue.reservations_events_dlq.id
}
