# ADR-003 — Banco próprio (RDS PostgreSQL) com um database por ambiente

| | |
|---|---|
| **Status** | Aceito (Terraform no plano 04, passo 5; criação dos databases no passo 6) |
| **Data** | 2026-11-29 (decisão) · 2026-12-12 (implementação) |

## Contexto

O enunciado exige banco próprio por serviço, com pelo menos um relacional e um NoSQL no conjunto. Os dados do OS
Service (OS, cliente, veículo, histórico de status, saga, outbox) são relacionais, com integridade referencial e
transações que juntam a mudança de status, a saga e o outbox (ADR-002). Os ambientes `homolog` e `prod` rodam no
mesmo cluster, e cada instância RDS custa crédito do Learner Lab.

## Decisão

- **PostgreSQL 16 no RDS**, exclusivo do OS Service (`oficina-fase4-os-service-postgres`). Nenhum outro serviço
  acessa este banco: Billing e Execution só conversam com o OS por mensagens.
- **Uma instância por serviço, com um database por ambiente** (`os_homolog`, `os_prod`). O Terraform cria só a
  instância. Os databases são criados pelo initContainer `db-init` do Deployment, porque o RDS não é público e nem o
  Terraform nem o runner do GitHub o alcançam.
- Rede fechada: o security group aceita a porta 5432 só a partir do cluster EKS e não tem regra de saída. Armazenamento
  criptografado e credenciais geradas pelo Terraform no Secrets Manager.
- Esquema versionado com **Flyway** (`V1` cadastros e OS, `V2` mensageria, `V3` saga); Hibernate só valida.
- O OS guarda uma **cópia de leitura** do que precisa dos outros serviços (`budget_id`, `budget_total`,
  `payment_status`), recebida por mensagem.

## Alternativas consideradas

- **Uma instância RDS por ambiente**: isolamento total, mas o dobro do custo de banco (4 instâncias somando OS e
  Billing).
- **Um schema por ambiente**: o Flyway criaria o schema sozinho, sem initContainer, mas isola menos (mesmo
  database, mesmos usuários) e mudaria a decisão já tomada.
- **DynamoDB**: a escolha NoSQL do projeto ficou com o Execution (catálogo e estoque); aqui as transações e as
  relações pesam mais.

## Consequências

- `homolog` e `prod` dividem a mesma instância: uma carga pesada num afeta o outro (aceitável no Lab).
- Sem snapshot final e sem Multi-AZ, porque o ambiente é criado e destruído no mesmo dia; backup automático de 7 dias.
