# ==============================================================================
# CREDENCIAIS
# ==============================================================================
# Senha aleatória, guardada no Secrets Manager junto com usuário, host e porta (JSON). O deploy (passo 6) lê o
# segredo e monta o Secret do K8s; a senha nunca fica em código, tfvars ou variable do GitHub.
# Learner Lab: a LabRole cria e lê segredos (validado na Fase 3, oficina-mvp-infra-db).
# ==============================================================================

resource "random_password" "db" {
  length  = 32
  special = false
}

resource "aws_secretsmanager_secret" "db" {
  name        = "${var.name_prefix}-rds-credentials"
  description = "Credenciais do PostgreSQL do OS Service - geradas pelo Terraform"
  # Lab: sem janela de recuperação. Com o padrão (30 dias) o nome fica reservado depois do destroy e o próximo
  # apply falha ("already scheduled for deletion"); o ambiente é recriado a cada demonstração.
  recovery_window_in_days = 0

  tags = {
    Name        = "${var.name_prefix}-rds-credentials"
    Description = "Credenciais do PostgreSQL do OS Service - geradas pelo Terraform"
  }
}

resource "aws_secretsmanager_secret_version" "db" {
  secret_id = aws_secretsmanager_secret.db.id
  secret_string = jsonencode({
    username = var.db_username
    password = random_password.db.result
    host     = aws_db_instance.this.address
    port     = aws_db_instance.this.port
  })
}

# ==============================================================================
# REDE
# ==============================================================================

resource "aws_db_subnet_group" "this" {
  name       = "${var.name_prefix}-db-subnets"
  subnet_ids = var.subnet_ids

  tags = {
    Name        = "${var.name_prefix}-db-subnets"
    Description = "Subnets do cluster EKS onde o RDS do OS Service pode rodar"
  }
}

# Sem bloco egress: o Terraform remove a regra padrão de saída liberada. O RDS só responde às conexões que
# recebe (o security group é stateful), então não precisa iniciar nenhuma saída.
resource "aws_security_group" "rds" {
  name        = "${var.name_prefix}-rds-sg"
  description = "PostgreSQL 5432 somente a partir do cluster EKS"
  vpc_id      = var.vpc_id

  ingress {
    description     = "PostgreSQL a partir do cluster EKS"
    from_port       = 5432
    to_port         = 5432
    protocol        = "tcp"
    security_groups = [var.eks_cluster_security_group_id]
  }

  tags = {
    Name        = "${var.name_prefix}-rds-sg"
    Description = "Libera o PostgreSQL 5432 somente para o cluster EKS"
  }
}

# ==============================================================================
# INSTÂNCIA
# ==============================================================================
# Sem Multi-AZ, sem snapshot final e sem proteção contra exclusão: ambiente de estudo no Learner Lab, recriado e
# destruído no mesmo dia. Criptografia em repouso ligada (chave gerenciada aws/rds, sem custo extra).
# Backup automático de 7 dias (SonarCloud S6364): sem custo no Lab, porque o armazenamento de backup até o tamanho
# do banco é gratuito e os backups somem junto com a instância no destroy (delete_automated_backups).
# Sem db_name: nasce só o database "postgres"; os_homolog e os_prod são criados pelo initContainer do deploy.
# ==============================================================================

resource "aws_db_instance" "this" {
  identifier     = "${var.name_prefix}-postgres"
  engine         = "postgres"
  engine_version = var.db_engine_version
  instance_class = var.db_instance_class

  allocated_storage = var.db_allocated_storage
  storage_type      = "gp3"
  storage_encrypted = true

  username = var.db_username
  password = random_password.db.result

  db_subnet_group_name   = aws_db_subnet_group.this.name
  vpc_security_group_ids = [aws_security_group.rds.id]

  multi_az                 = false
  publicly_accessible      = false
  skip_final_snapshot      = true
  deletion_protection      = false
  backup_retention_period  = 7
  delete_automated_backups = true
  copy_tags_to_snapshot    = true

  tags = {
    Name        = "${var.name_prefix}-postgres"
    Description = "PostgreSQL do OS Service - ordens de servico, cadastros e saga"
  }
}
