variable "project_name" {
  description = "Prefixo dos nomes (oficina-fase4)"
  type        = string
}

variable "environment" {
  description = "Ambiente (homolog ou prod): sufixo dos nomes, igual ao MESSAGING_ENV do app"
  type        = string
}

variable "replies_visibility_timeout_seconds" {
  description = "Tempo até uma resposta não apagada voltar para a fila"
  type        = number
}

variable "replies_max_receive_count" {
  description = "Recebimentos antes de a resposta ir para a DLQ"
  type        = number
}
