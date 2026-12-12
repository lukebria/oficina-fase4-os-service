# ==============================================================================
# MENSAGERIA DE UM AMBIENTE (plano 04.3, decisão 14: FIFO)
# ==============================================================================
# Nomes no formato que o app monta: oficina-fase4-<nome>-<env>.fifo (QueueUrlResolver). Deduplicação pelo
# MessageDeduplicationId que o app envia (= messageId), por isso content_based_deduplication = false.
# Criptografia com chaves gerenciadas pela AWS (sem custo de chave própria). Sem queue policy: Billing e Execution
# estão na mesma conta e usam a LabRole, que já pode enviar para a fila.
# ==============================================================================

locals {
  replies_name = "${var.project_name}-os-saga-replies-${var.environment}"
  events_name  = "${var.project_name}-os-events-${var.environment}"
}

# DLQ: recebe as respostas que falharam replies_max_receive_count vezes (ilegíveis ou com erro persistente).
# Retenção máxima (14 dias) para dar tempo de investigar e reprocessar (redrive).
resource "aws_sqs_queue" "replies_dlq" {
  name                        = "${local.replies_name}-dlq.fifo"
  fifo_queue                  = true
  content_based_deduplication = false
  message_retention_seconds   = 1209600
  sqs_managed_sse_enabled     = true

  tags = {
    Name        = "${local.replies_name}-dlq.fifo"
    Description = "DLQ das respostas da saga do OS Service - ${var.environment}"
  }
}

# Respostas de Billing e Execution para o orquestrador. Long polling de 20 s, como o consumidor do app.
resource "aws_sqs_queue" "replies" {
  name                        = "${local.replies_name}.fifo"
  fifo_queue                  = true
  content_based_deduplication = false
  visibility_timeout_seconds  = var.replies_visibility_timeout_seconds
  message_retention_seconds   = 345600
  receive_wait_time_seconds   = 20
  sqs_managed_sse_enabled     = true

  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.replies_dlq.arn
    maxReceiveCount     = var.replies_max_receive_count
  })

  tags = {
    Name        = "${local.replies_name}.fifo"
    Description = "Respostas de Billing e Execution para o orquestrador da saga - ${var.environment}"
  }
}

# A DLQ só aceita mensagens vindas da fila de respostas deste ambiente.
resource "aws_sqs_queue_redrive_allow_policy" "replies_dlq" {
  queue_url = aws_sqs_queue.replies_dlq.id

  redrive_allow_policy = jsonencode({
    redrivePermission = "byQueue"
    sourceQueueArns   = [aws_sqs_queue.replies.arn]
  })
}

# Evento OrdemServicoStatusAlterado. Nasce sem assinantes: a notificação por e-mail roda no próprio OS Service, e
# futuros consumidores assinam com uma fila FIFO no Terraform deles.
resource "aws_sns_topic" "events" {
  name                        = "${local.events_name}.fifo"
  fifo_topic                  = true
  content_based_deduplication = false
  kms_master_key_id           = "alias/aws/sns"

  tags = {
    Name        = "${local.events_name}.fifo"
    Description = "Eventos de dominio do OS Service - ${var.environment}"
  }
}
