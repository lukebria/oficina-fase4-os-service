variable "name_prefix" {
  description = "Prefixo dos nomes (oficina-fase4-os-service)"
  type        = string
}

variable "db_engine_version" {
  description = "Versão do PostgreSQL"
  type        = string
}

variable "db_instance_class" {
  description = "Classe da instância RDS"
  type        = string
}

variable "db_allocated_storage" {
  description = "Armazenamento em GB"
  type        = number
}

variable "db_username" {
  description = "Usuário administrador do PostgreSQL"
  type        = string
  sensitive   = true
}

variable "vpc_id" {
  description = "VPC do cluster EKS"
  type        = string
}

variable "subnet_ids" {
  description = "Subnets do cluster EKS (DB subnet group)"
  type        = list(string)
}

variable "eks_cluster_security_group_id" {
  description = "Security group do cluster EKS: o único que recebe a porta 5432"
  type        = string
}
