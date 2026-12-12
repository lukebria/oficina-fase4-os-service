# Infra do OS Service (Terraform)

Recursos **próprios** do OS Service. O cluster, a rede, o ECR e o Kong ficam no `oficina-fase4-infra-k8s`; as filas
de comando do Billing e do Execution, no Terraform de cada um.

| Recurso | Nome | Observação |
|---|---|---|
| RDS PostgreSQL 16 | `oficina-fase4-os-service-postgres` | `db.t3.micro`, 20 GB gp3, criptografado, não público. Um database por ambiente (`os_homolog`, `os_prod`), criados pelo initContainer do deploy |
| Security group | `oficina-fase4-os-service-rds-sg` | 5432 aceita só o SG do cluster EKS, sem regra de saída |
| Secrets Manager | `oficina-fase4-os-service-rds-credentials` | JSON com `username`, `password`, `host` e `port`; senha gerada pelo Terraform |
| SQS FIFO (por ambiente) | `oficina-fase4-os-saga-replies-<env>.fifo` | Respostas de Billing e Execution: visibility 60 s, long polling 20 s, DLQ após 5 recebimentos |
| SQS FIFO DLQ (por ambiente) | `oficina-fase4-os-saga-replies-<env>-dlq.fifo` | Retenção de 14 dias; só aceita mensagens da fila de respostas |
| SNS FIFO (por ambiente) | `oficina-fase4-os-events-<env>.fifo` | `OrdemServicoStatusAlterado`; criptografado com `aws/sns` |

`<env>` = `homolog` e `prod`, os dois no mesmo state (o RDS também é um só). Os nomes batem com os que o app monta
(`QueueUrlResolver` + `MESSAGING_ENV`).

## Dependências
- `oficina-fase4-infra-k8s` no ar: o `terraform_remote_state` lê `vpc_id`, `subnet_ids` e
  `eks_cluster_security_group_id`, e a tabela de lock `oficina-fase4-tf-lock` é criada por ele.
- State: bucket `oficina-mvp-tfstate-<conta>` (calculado por `scripts/state-bucket.sh`), key
  `oficina-fase4/os-service/terraform.tfstate`.

## Como subir e derrubar
- **Pelo GitHub Actions**: `Infra (Terraform)` com `plan` ou `apply`; `Destroy (infra do OS Service)` digitando
  `destroy`. O `cd.yml` chama o `infra.yml` antes do deploy.
- **Localmente** (credenciais do Learner Lab em `~/.aws/credentials`):
  ```bash
  BUCKET=$(scripts/state-bucket.sh)
  terraform -chdir=infra init -backend-config="bucket=$BUCKET"
  terraform -chdir=infra apply -var="infra_state_bucket=$BUCKET"
  terraform -chdir=infra destroy -var="infra_state_bucket=$BUCKET"
  ```
- Ordem: sobe depois do `infra-k8s` e é derrubada antes dele.

## Outputs

| Output | Uso |
|---|---|
| `rds_endpoint`, `rds_port`, `rds_identifier` | `DB_HOST`/`DB_PORT` do app |
| `rds_secret_name` | O deploy lê usuário e senha daqui |
| `rds_security_group_id` | Conferência |
| `os_events_topic_arns` | `OS_EVENTS_TOPIC_ARN` de cada ambiente |
| `saga_replies_queue_urls`, `saga_replies_dlq_urls` | Conferência e alerta de DLQ (plano 09) |

## Escolhas para o Learner Lab
- Sem IAM novo (o Lab não deixa criar roles): os pods usam a LabRole do nó.
- Sem Multi-AZ, sem snapshot final, sem proteção contra exclusão e segredo sem janela de recuperação: o ambiente
  é criado e destruído no mesmo dia.
- O SonarCloud analisa esta pasta. Hotspots que vêm dessas escolhas são revisados e justificados no painel.
