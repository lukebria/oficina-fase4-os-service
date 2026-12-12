output "rds_endpoint" {
  description = "Host do RDS PostgreSQL (DB_HOST do app)"
  value       = module.rds.endpoint
}

output "rds_port" {
  description = "Porta do RDS PostgreSQL (DB_PORT do app)"
  value       = module.rds.port
}

output "rds_identifier" {
  description = "Identificador da instância RDS (o deploy descobre o endpoint por ele)"
  value       = module.rds.identifier
}

output "rds_secret_name" {
  description = "Segredo no Secrets Manager com username, password, host e port do banco (JSON)"
  value       = module.rds.secret_name
}

output "rds_security_group_id" {
  description = "Security group do RDS (5432 liberada só para o cluster EKS)"
  value       = module.rds.security_group_id
}

output "os_events_topic_arns" {
  description = "ARN do tópico SNS FIFO de eventos por ambiente (OS_EVENTS_TOPIC_ARN do app)"
  value       = { for env, m in module.messaging : env => m.events_topic_arn }
}

output "saga_replies_queue_urls" {
  description = "URL da fila de respostas da saga por ambiente (o app a descobre pelo nome; aqui para conferência)"
  value       = { for env, m in module.messaging : env => m.replies_queue_url }
}

output "saga_replies_dlq_urls" {
  description = "URL da DLQ das respostas por ambiente (alerta de DLQ do plano 09)"
  value       = { for env, m in module.messaging : env => m.replies_dlq_url }
}
