locals {
  name_prefix = "${var.project_name}-${var.service_name}"

  # Mesmo padrão de tags do oficina-fase4-infra-k8s: tudo filtrável no Tag Editor por Project = oficina-fase4.
  common_tags = {
    Project    = var.project_name
    Repository = "oficina-fase4-os-service"
    Component  = var.service_name
    ManagedBy  = "terraform"
    Course     = "FIAP POSTECH 12SOAT - Tech Challenge Fase 4"
  }
}

# PostgreSQL próprio do OS Service (decisão 4). Os databases os_homolog e os_prod são criados por um initContainer
# no deploy (plano 04.5, pergunta 1), porque o RDS não é público e nem o Terraform nem o runner o alcançam.
module "rds" {
  source = "./modules/rds"

  name_prefix          = local.name_prefix
  db_engine_version    = var.db_engine_version
  db_instance_class    = var.db_instance_class
  db_allocated_storage = var.db_allocated_storage
  db_username          = var.db_username

  vpc_id                        = data.terraform_remote_state.infra_k8s.outputs.vpc_id
  subnet_ids                    = data.terraform_remote_state.infra_k8s.outputs.subnet_ids
  eks_cluster_security_group_id = data.terraform_remote_state.infra_k8s.outputs.eks_cluster_security_group_id
}

# Fila de respostas da saga (+ DLQ) e tópico de eventos, um conjunto por ambiente. As filas de comando do Billing e
# do Execution ficam no Terraform de cada um: aqui só as entradas do OS Service.
module "messaging" {
  source   = "./modules/messaging"
  for_each = toset(var.environments)

  project_name                       = var.project_name
  environment                        = each.key
  replies_visibility_timeout_seconds = var.replies_visibility_timeout_seconds
  replies_max_receive_count          = var.replies_max_receive_count
}
