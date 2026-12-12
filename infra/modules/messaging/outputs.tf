output "replies_queue_url" {
  description = "URL da fila de respostas"
  value       = aws_sqs_queue.replies.id
}

output "replies_dlq_url" {
  description = "URL da DLQ das respostas"
  value       = aws_sqs_queue.replies_dlq.id
}

output "events_topic_arn" {
  description = "ARN do tópico de eventos"
  value       = aws_sns_topic.events.arn
}
