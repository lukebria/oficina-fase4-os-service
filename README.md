# oficina-fase4-os-service

[![Quality Gate](https://sonarcloud.io/api/project_badges/measure?project=lukebria_oficina-fase4-os-service&metric=alert_status)](https://sonarcloud.io/summary/overall?id=lukebria_oficina-fase4-os-service) [![Coverage](https://sonarcloud.io/api/project_badges/measure?project=lukebria_oficina-fase4-os-service&metric=coverage)](https://sonarcloud.io/component_measures?id=lukebria_oficina-fase4-os-service&metric=coverage) [![Bugs](https://sonarcloud.io/api/project_badges/measure?project=lukebria_oficina-fase4-os-service&metric=bugs)](https://sonarcloud.io/summary/overall?id=lukebria_oficina-fase4-os-service) [![Vulnerabilities](https://sonarcloud.io/api/project_badges/measure?project=lukebria_oficina-fase4-os-service&metric=vulnerabilities)](https://sonarcloud.io/summary/overall?id=lukebria_oficina-fase4-os-service) [![Code Smells](https://sonarcloud.io/api/project_badges/measure?project=lukebria_oficina-fase4-os-service&metric=code_smells)](https://sonarcloud.io/summary/overall?id=lukebria_oficina-fase4-os-service)

**OS Service** da oficina mecânica (Tech Challenge Fase 4, POSTECH/FIAP 12SOAT): ordens de serviço, cadastros do
atendimento e **orquestrador da Saga** que coordena o Billing Service e o Execution Service.

| Repositório | Papel |
|---|---|
| **oficina-fase4-os-service** (este) | OS, status e histórico, clientes, veículos, login interno, orquestrador da saga |
| [oficina-fase4-billing-service](https://github.com/lukebria/oficina-fase4-billing-service) | Orçamento, aprovação e pagamento (Mercado Pago) |
| [oficina-fase4-execution-service](https://github.com/lukebria/oficina-fase4-execution-service) | Diagnóstico, catálogo, estoque e execução (DynamoDB) |
| [oficina-fase4-infra-k8s](https://github.com/lukebria/oficina-fase4-infra-k8s) | EKS, ECR, Kong, New Relic |
| [oficina-fase4-auth-function](https://github.com/lukebria/oficina-fase4-auth-function) | Lambda de autenticação do cliente por CPF |

## Sumário
[Responsabilidades](#responsabilidades) · [Stack](#stack) · [Arquitetura](#arquitetura) ·
[Saga](#saga-estratégia-e-justificativa) · [Mensageria](#mensageria) · [Dados](#modelo-de-dados) · [APIs](#apis) ·
[Qualidade e cobertura](#qualidade-e-cobertura) · [Como rodar](#como-rodar) · [Infra](#infra-própria-terraform) ·
[Deploy](#deploy-kubernetes) · [Branches](#fluxo-de-branches)

## Responsabilidades
- **Ordem de serviço**: abertura (que inicia a saga), consulta, histórico de status e entrega ao cliente. As demais
  mudanças de status vêm da saga.
- **Cadastros do atendimento**: clientes, veículos, usuários internos (admin, atendente, mecânico) e login, que
  emite o JWT validado também pelos outros serviços.
- **Orquestrador da Saga**: conduz diagnóstico → orçamento → aprovação → pagamento → execução e dispara as
  compensações.
- **Consulta pública** da OS pelo cliente (JWT da Lambda) e **endpoint interno** de cliente por CPF para a Lambda.
- **Relatório** de tempo médio por status.

Itens, preços, orçamento e pagamento ficam no Billing; diagnóstico, peças e execução, no Execution. O OS recebe só o
resultado, por mensagem, e nunca acessa o banco de outro serviço.

## Stack
Java 21 · Spring Boot 4 (Web, Security, Data JPA, Validation, Actuator, Mail) · PostgreSQL 16 (RDS) + Flyway ·
Amazon SQS/SNS **FIFO** (AWS SDK v2) · JWT (jjwt) · springdoc-openapi · OpenTelemetry → New Relic · JUnit 5,
Mockito, Testcontainers, **Cucumber** · JaCoCo, PMD, SpotBugs, Checkstyle, SonarCloud · Docker · Kubernetes (EKS) +
Kong · Terraform · GitHub Actions.

## Arquitetura

Hexagonal, por módulo (`customer`, `vehicle`, `auth`, `serviceorder`, `report`, `saga`, `messaging`, `shared`):
domínio puro, casos de uso com portas de entrada e saída, e adapters REST, SQS, agendamento, JPA e SNS/SQS.
Detalhes em [`docs/architecture.md`](docs/architecture.md) e decisões em [`docs/architecture/adrs/`](docs/architecture/adrs/).

```mermaid
flowchart LR
    admin([Atendente / Mecânico / Admin]) -->|JWT admin| kong
    cliente([Cliente]) -->|JWT cliente| kong
    kong[Kong /os/**] --> web
    subgraph os[OS Service]
        web[REST] --> app[Casos de uso + SagaOrchestrator]
        app --> outbox[(outbox)]
        relay[OutboxRelay] --> outbox
        listener[Consumidor de respostas] --> app
        job[Verificador de prazos] --> app
    end
    app --> rds[(RDS PostgreSQL)]
    outbox --- rds
    relay -->|comandos| exq[[execution-commands.fifo]] --> exe[Execution]
    relay -->|comandos| biq[[billing-commands.fifo]] --> bil[Billing]
    relay -->|eventos| sns{{os-events.fifo}}
    exe --> rq[[os-saga-replies.fifo]]
    bil --> rq
    rq --> listener
    rq -. 5 falhas .-> dlq[[DLQ]]
```

| ADR | Decisão |
|---|---|
| [ADR-001](docs/architecture/adrs/ADR-001-saga-orquestrada.md) | Saga orquestrada, com o orquestrador no OS Service |
| [ADR-002](docs/architecture/adrs/ADR-002-mensageria-fifo-outbox.md) | SQS/SNS FIFO, outbox transacional e consumidor idempotente |
| [ADR-003](docs/architecture/adrs/ADR-003-banco-proprio.md) | RDS PostgreSQL próprio, com um database por ambiente |
| [ADR-004](docs/architecture/adrs/ADR-004-contratos-sem-lib-compartilhada.md) | Contratos v1 por repositório, sem biblioteca compartilhada |
| [ADR-005](docs/architecture/adrs/ADR-005-prazos-e-compensacoes.md) | Prazos por passo e compensações confirmadas |
| [ADR-006](docs/architecture/adrs/ADR-006-deploy-e-ambientes.md) | CD depois do CI verde e dois ambientes no mesmo Kong |

## Saga: estratégia e justificativa

**Estratégia: Saga orquestrada**, com o orquestrador dentro do OS Service
([ADR-001](docs/architecture/adrs/ADR-001-saga-orquestrada.md)).

**Por que orquestrada, e não coreografada**
- O fluxo da OS tem **ordem rígida** e **compensações que dependem do passo** em que a falha aconteceu. Numa máquina
  de estados num lugar só, isso fica explícito e testável. Na coreografia, cada serviço teria de saber o que desfazer
  quando *outro* falha, e a regra ficaria espalhada pelos 3 repositórios.
- **Visibilidade**: `GET /os/api/sagas/{osId}` mostra estado, passo atual, prazo, compensações pendentes e a linha do
  tempo completa da saga.
- **Prazos**: só um dono central sabe o que está esperando e pode compensar quando o prazo vence.
- **Por que no OS Service**: ele já é o dono da OS e do status, então a mudança de status, a decisão da saga e os
  comandos (outbox) entram na mesma transação, sem um 4º serviço e um 4º banco no Learner Lab.

**Fluxo feliz**

```mermaid
sequenceDiagram
    autonumber
    actor At as Atendente
    participant OS as OS Service
    participant EX as Execution
    participant BI as Billing
    actor Cl as Cliente
    At->>OS: abre a OS
    OS->>EX: IniciarDiagnostico
    EX-->>OS: DiagnosticoIniciado (EM_DIAGNOSTICO)
    EX-->>OS: DiagnosticoConcluido
    OS->>BI: GerarOrcamento
    BI-->>OS: OrcamentoGerado (AGUARDANDO_APROVACAO)
    Cl->>BI: aprova
    BI-->>OS: OrcamentoAprovado (AGUARDANDO_PAGAMENTO)
    Cl->>BI: paga
    BI-->>OS: PagamentoConfirmado
    OS->>EX: ExecutarServico
    EX-->>OS: ExecucaoIniciada (EM_EXECUCAO)
    EX-->>OS: ExecucaoFinalizada (FINALIZADA)
    At->>OS: registra a entrega (ENTREGUE)
```

**Estados da saga**

```mermaid
stateDiagram-v2
    [*] --> RUNNING
    RUNNING --> COMPLETED: ExecucaoFinalizada
    RUNNING --> COMPENSATING: recusa, falha ou prazo vencido
    COMPENSATING --> COMPENSATED: todas as compensações confirmadas
    COMPENSATING --> FAILED: sem confirmação após 3 reenvios
    COMPLETED --> [*]
    COMPENSATED --> [*]
    FAILED --> [*]
```

**Compensações** ([ADR-005](docs/architecture/adrs/ADR-005-prazos-e-compensacoes.md)): enviadas juntas, na ordem
inversa dos passos feitos. A saga só termina `COMPENSATED` quando cada uma é confirmada.

| Gatilho | Status da OS | Compensações |
|---|---|---|
| Prazo do diagnóstico (48 h) | `CANCELADA` | `CancelarDiagnostico` |
| `OrcamentoRecusado` | `RECUSADA` | `CancelarOrcamento`, `CancelarDiagnostico` |
| `PagamentoRecusado` ou prazo de orçamento (5 min), aprovação (7 dias) ou pagamento (48 h) | `CANCELADA` | `CancelarOrcamento`, `CancelarDiagnostico` |
| `ExecucaoFalhou` (ex.: `SEM_ESTOQUE`) ou prazo do início da execução (10 min) | `CANCELADA` | `LiberarReserva`, `EstornarPagamento`, `CancelarOrcamento` |
| `PagamentoConfirmado` com a saga já cancelada | — | `EstornarPagamento` |

- Compensação sem confirmação em 10 min: reenvio das pendentes, até 3 vezes; depois a saga fica `FAILED`
  (intervenção manual, com a linha do tempo mostrando o que faltou).
- Resposta fora de hora ou repetida: ignorada e registrada na linha do tempo, sem ir para a DLQ.
- Prazos encurtáveis por variável de ambiente (`SAGA_TIMEOUT_*`) para a demonstração.

**Garantias**: outbox transacional (nenhum comando se perde nem sai sem o commit), consumidor idempotente
(`processed_message`), FIFO com `MessageGroupId = sagaId` (ordem por saga), lock otimista na saga (resposta e prazo
vencido ao mesmo tempo) e DLQ para o que não puder ser processado.

## Mensageria

| Fila / tópico (`<env>` = `homolog` ou `prod`) | Dono | Papel |
|---|---|---|
| `oficina-fase4-os-saga-replies-<env>.fifo` (+ `-dlq.fifo`) | OS (este repositório) | Respostas de Billing e Execution |
| `oficina-fase4-os-events-<env>.fifo` (SNS) | OS (este repositório) | `OrdemServicoStatusAlterado` |
| `oficina-fase4-billing-commands-<env>.fifo` | Billing | `GerarOrcamento`, `CancelarOrcamento`, `EstornarPagamento` |
| `oficina-fase4-execution-commands-<env>.fifo` | Execution | `IniciarDiagnostico`, `ExecutarServico`, `CancelarDiagnostico`, `LiberarReserva` |

Envelope, regras e um exemplo JSON de cada mensagem em [`docs/contracts/`](docs/contracts/README.md)
([ADR-004](docs/architecture/adrs/ADR-004-contratos-sem-lib-compartilhada.md)). A mensageria fica desligada por
padrão (`MESSAGING_ENABLED=false`): localmente e nos testes nada precisa da AWS.

## Modelo de dados

PostgreSQL próprio, versionado com Flyway (`V1` cadastros e OS, `V2` outbox e idempotência, `V3` saga). Diagrama
completo em [`docs/diagramas/05-er.mmd`](docs/diagramas/05-er.mmd).

```mermaid
erDiagram
    customers ||--o{ vehicles : possui
    customers ||--o{ service_orders : abre
    vehicles ||--o{ service_orders : recebe
    service_orders ||--o{ service_order_status_history : historico
    service_orders ||--|| saga_instance : conduzida_por
    saga_instance ||--o{ saga_step_history : linha_do_tempo
```

Tabelas sem relação com as demais: `users`, `outbox` e `processed_message`.

## APIs

Swagger: `/os/swagger-ui.html` (local: http://localhost:3000/os/swagger-ui.html). Collection Postman com login
automático e ambientes local, homolog e prod em [`docs/postman/`](docs/postman/README.md).

| Método e caminho (prefixo `/os`) | Quem pode |
|---|---|
| `POST /api/auth/login` | Público (emite o JWT de admin, atendente ou mecânico) |
| `GET/POST /api/customers`, `GET/PUT /api/customers/{id}` | Admin, atendente, mecânico |
| `DELETE /api/customers/{id}` | Admin |
| `GET/POST /api/vehicles`, `GET/PUT /api/vehicles/{id}` | Admin, atendente, mecânico |
| `DELETE /api/vehicles/{id}` | Admin |
| `GET/POST /api/service-orders`, `GET /api/service-orders/{id}` | Admin, atendente, mecânico (abrir a OS inicia a saga) |
| `POST /api/service-orders/{id}/delivery` | Admin, atendente |
| `GET /api/sagas/{osId}` | Admin, atendente, mecânico (estado e linha do tempo da saga) |
| `GET /api/reports/average-execution-time` | Admin |
| `GET /api/public/service-orders/{code}` | Cliente (JWT da Lambda, validado também no Kong) |
| `GET /api/internal/customers/{document}` | Lambda (`X-Internal-Api-Key`) |
| `GET /actuator/health`, `/actuator/health/{liveness,readiness}` | Público (probes) |

## Qualidade e cobertura

| Indicador | Valor (`master`, 12/12/2026) | Fonte |
|---|---|---|
| Testes | **214** (unitários, integração e BDD) | [SonarCloud](https://sonarcloud.io/component_measures?id=lukebria_oficina-fase4-os-service&metric=tests) |
| Cenários BDD (Cucumber, em português) | **9**: fluxo feliz até a entrega, 6 de compensação e 2 de mensagens inesperadas | [`src/test/resources/features/`](src/test/resources/features/) |
| Cobertura (SonarCloud) | **95,5%** (linhas: 97,4%) | [SonarCloud](https://sonarcloud.io/component_measures?id=lukebria_oficina-fase4-os-service&metric=coverage) |
| Gate de cobertura | JaCoCo **≥ 80%** de linhas no serviço inteiro; abaixo disso o build falha | `pom.xml` (`jacoco-maven-plugin`) |
| Bugs e vulnerabilidades | **0 / 0**, quality gate aprovado (Java, Terraform e Kubernetes analisados) | [Painel do SonarCloud](https://sonarcloud.io/summary/overall?id=lukebria_oficina-fase4-os-service) |

- O relatório HTML do JaCoCo fica em cada execução do CI, no artefato `jacoco-report`
  ([execuções do CI](https://github.com/lukebria/oficina-fase4-os-service/actions/workflows/ci.yml)).
- Jobs do CI: `build-test` (testes, BDD e gate JaCoCo), `static-analysis` (PMD, SpotBugs + FindSecBugs,
  Checkstyle), `terraform`, `k8s` (kubeconform), `docker` (build da imagem) e `sonarcloud` (quality gate).
- Os badges no topo se atualizam a cada análise de `master`.

## Como rodar

**Testes** (Java 21):
```bash
./mvnw verify                      # unitários, integração (H2), BDD e gate de cobertura
./mvnw test -Dtest=SagaBddTest     # só os cenários BDD da saga
```
Os testes com Testcontainers (migrações Flyway num PostgreSQL real e persistência da saga) rodam quando o Docker
está disponível. Sem Docker eles são pulados, e o CI sempre os executa.

**Local com Docker Compose** (PostgreSQL + serviço, mensageria desligada):
```bash
cp .env.example .env   # ajuste e-mail SMTP e segredos se quiser
docker compose up --build
```
Swagger em http://localhost:3000/os/swagger-ui.html. Login inicial: `admin@oficina.com` / `Admin@123`
(`SEED_ADMIN_*`).

## Infra própria (Terraform)

RDS PostgreSQL (senha no Secrets Manager), fila de respostas SQS FIFO com DLQ e tópico SNS FIFO por ambiente, em
[`infra/`](infra/README.md). Validada no CI (`fmt` e `validate`, sem credenciais) e analisada pelo SonarCloud.
`plan`/`apply` pelo workflow `Infra (Terraform)` e destroy pelo `Destroy (infra do OS Service)`.

## Deploy (Kubernetes)

O workflow `CD` roda depois do CI verde num push em `homolog` ou `master`, ou por disparo manual. Ele só roda com a
variable `DEPLOY_ENABLED=true` (ou no disparo manual), porque gasta crédito do Learner Lab. Etapas:
`infra.yml` (Terraform) → imagem no ECR `oficina-fase4-os-service` (tag = SHA) → `kubectl apply` de [`k8s/`](k8s/) →
`rollout status` → smoke test em `/os/actuator/health` pelo Kong.

| Branch | Namespace | Host no Kong | Database |
|---|---|---|---|
| `master` | `prod` | hostname do Load Balancer do Kong | `os_prod` |
| `homolog` | `homolog` | `homolog.oficina-fase4.local` (enviar o cabeçalho `Host`) | `os_homolog` |

- Exemplo em homolog: `curl -H "Host: homolog.oficina-fase4.local" http://<lb-do-kong>/os/actuator/health`.
- O initContainer `db-init` cria o database do ambiente se ele não existir. Usuário e senha vêm do Secrets Manager e
  nunca passam por arquivo.
- Pod sem root, sem token do Kubernetes e com sistema de arquivos só de leitura; HPA de 1 a 3 réplicas por CPU.
- Pré-requisitos: `oficina-fase4-infra-k8s` no ar, credenciais AWS válidas nos secrets do repositório e os secrets
  da aplicação (`JWT_SECRET`, `CUSTOMER_JWT_SECRET`, `INTERNAL_API_KEY`, `SEED_ADMIN_PASSWORD`, `MAIL_*`,
  `NEW_RELIC_LICENSE_KEY`).
- Prazos da saga encurtáveis pelas variables `SAGA_TIMEOUT_*` (ex.: `SAGA_TIMEOUT_PAYMENT=3m`).
- Para derrubar: rodar `Destroy (infra do OS Service)` antes do destroy do infra-k8s; os recursos do Kubernetes
  somem com o cluster. Para tirar só o serviço do ar: `kubectl delete -n <ns> deployment/os-service service/os-service
  hpa/os-service ingress/os-service ingress/os-service-public configmap/os-service-config secret/os-service-secrets`.

Fluxo completo de CI/CD em [`docs/diagramas/06-cicd.mmd`](docs/diagramas/06-cicd.mmd).

## Observabilidade
Logs JSON com `trace.id` e `correlationId`, traces OpenTelemetry que atravessam as filas (`traceparent`) e métricas
da saga (`saga.started`, `saga.compensated`, `saga.timeout`, `messaging.outbox.failed`...), exportados para o New
Relic. Detalhes em [`docs/architecture.md`](docs/architecture.md#observabilidade).

## Fluxo de branches
`feat/*` → `homolog` → `master`, sempre por PR. `master` e `homolog` são protegidas, com os checks do CI.
