output "endpoint" {
  description = "Host da instância"
  value       = aws_db_instance.this.address
}

output "port" {
  description = "Porta da instância"
  value       = aws_db_instance.this.port
}

output "identifier" {
  description = "Identificador da instância"
  value       = aws_db_instance.this.identifier
}

output "secret_name" {
  description = "Nome do segredo com as credenciais"
  value       = aws_secretsmanager_secret.db.name
}

output "security_group_id" {
  description = "Security group do RDS"
  value       = aws_security_group.rds.id
}
