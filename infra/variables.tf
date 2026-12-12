variable "aws_region" {
  description = "Região AWS"
  type        = string
  default     = "us-east-1"
}

variable "project_name" {
  description = "Prefixo dos recursos da Fase 4 (os nomes das filas precisam bater com o QueueUrlResolver do app)"
  type        = string
  default     = "oficina-fase4"
}

variable "service_name" {
  description = "Nome do microsserviço, usado nos nomes do RDS, do segredo e do security group"
  type        = string
  default     = "os-service"
}

variable "environments" {
  description = "Ambientes (namespaces do K8s). Cada um ganha fila de respostas + DLQ + tópico; o RDS é um só, com um database por ambiente (decisão 12)"
  type        = list(string)
  default     = ["homolog", "prod"]
}

variable "db_engine_version" {
  description = "Versão do PostgreSQL"
  type        = string
  default     = "16"
}

variable "db_instance_class" {
  description = "Classe da instância RDS"
  type        = string
  default     = "db.t3.micro"
}

variable "db_allocated_storage" {
  description = "Armazenamento do RDS em GB"
  type        = number
  default     = 20
}

variable "db_username" {
  description = "Usuário administrador do PostgreSQL"
  type        = string
  default     = "oficina"
  sensitive   = true
}

variable "replies_visibility_timeout_seconds" {
  description = "Tempo até uma resposta não apagada voltar para a fila (plano 04.3)"
  type        = number
  default     = 60
}

variable "replies_max_receive_count" {
  description = "Recebimentos de uma resposta antes de ela ir para a DLQ (plano 04.3)"
  type        = number
  default     = 5
}

variable "infra_state_bucket" {
  description = "Bucket do state do oficina-fase4-infra-k8s (oficina-mvp-tfstate-<conta>, calculado por scripts/state-bucket.sh)"
  type        = string
}

variable "infra_state_key" {
  description = "Key do state do oficina-fase4-infra-k8s"
  type        = string
  default     = "oficina-fase4/infra-k8s/terraform.tfstate"
}
