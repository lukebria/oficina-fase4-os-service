# Arquitetura do OS Service

Detalhe do que o [README](../README.md) resume. As decisões e as alternativas estão nas
[ADRs](architecture/adrs/), os contratos de mensagem em [`contracts/`](contracts/README.md) e os diagramas em
[`diagramas/`](diagramas/README.md).

## Papel no sistema

O OS Service é a porta de entrada do atendimento e o **orquestrador da saga** da ordem de serviço (ADR-001).
- **É dono de**: OS e histórico de status, clientes, veículos, usuários internos e login (emite o JWT de admin),
  relatório de tempo médio por status, estado da saga.
- **Não é dono de**: itens, preços, orçamento e pagamento (Billing); diagnóstico, peças, estoque e execução
  (Execution). Esses dados chegam por mensagem, e o OS guarda só uma cópia de leitura (`budget_id`, `budget_total`,
  `payment_status`).

## Camadas (hexagonal)

Cada módulo (`customer`, `vehicle`, `auth`, `serviceorder`, `report`, `saga`, `messaging`) segue a mesma divisão:

| Camada | Conteúdo | Depende de |
|---|---|---|
| `domain` | Entidades e regras puras: `ServiceOrder` e a política de transição de status, `SagaInstance` (máquina de estados), records de contrato | Nada de framework |
| `application` | Casos de uso e portas: `ServiceOrderService`, `SagaOrchestrator`, `SagaTimeoutHandler`, `OutboxWriter`, `OutboxRelay`, `ReplyDispatcher`; portas `port/in` (o que o mundo pede) e `port/out` (o que o caso de uso precisa) | `domain` |
| `adapter/in` | REST (`web`), consumidor SQS (`sqs`), jobs agendados (`scheduling`) | `application` (portas de entrada) |
| `adapter/out` | JPA (`persistence`), SQS/SNS (`aws`), tracing, e-mail | Implementam as portas de saída |
| `shared` | Segurança (JWT, chave interna), config, exceções e handler HTTP, observabilidade (`CorrelationIdFilter`, `BusinessMetrics`) | — |

A máquina de estados da saga não conhece Spring nem banco: recebe a resposta e o momento atual, e devolve uma
**decisão** (comandos a enviar, atualização da OS, entradas da linha do tempo). Por isso é testada só com testes
unitários (`SagaInstanceTest`) e os cenários BDD exercitam o conjunto.

## Caminho de uma mensagem

```mermaid
sequenceDiagram
    participant UC as Caso de uso (transação)
    participant DB as PostgreSQL
    participant R as OutboxRelay
    participant Q as SQS FIFO
    participant S as Billing / Execution
    participant L as SagaReplySqsListener
    participant D as ReplyDispatcher
    participant O as SagaOrchestrator

    UC->>DB: muda OS + saga e grava comando no outbox (mesmo commit)
    loop a cada 1 s
        R->>DB: pendentes (FOR UPDATE SKIP LOCKED, ordem por saga)
        R->>Q: SendMessage (MessageGroupId = sagaId, DeduplicationId = messageId)
        R->>DB: marca SENT (ou agenda nova tentativa)
    end
    S->>Q: resposta na os-saga-replies
    L->>Q: ReceiveMessage (long polling 20 s)
    L->>D: corpo da mensagem
    D->>DB: messageId já processado? (processed_message)
    D->>O: resposta tipada
    O->>DB: decisão da saga + novos comandos no outbox + processed_message (mesmo commit)
    L->>Q: DeleteMessage
```

- Os comandos e o evento `OrdemServicoStatusAlterado` (tópico SNS FIFO, grupo `os-<id>`) passam pelo mesmo outbox.
- O relay ignora mensagens de uma saga enquanto houver uma mais antiga pendente no mesmo grupo, para preservar a
  ordem.
- O `traceparent` do contexto atual vai nos atributos da mensagem, e o listener restaura o trace ao consumir.

## Tratamento de falhas

| Situação | Comportamento |
|---|---|
| SQS fora do ar ao publicar | O relay tenta de novo com backoff exponencial (2 s até 5 min); após 10 tentativas a mensagem fica `FAILED` e a métrica `messaging.outbox.failed` sobe. A transação de negócio já foi confirmada e nada se perde |
| Erro ao processar uma resposta | Rollback, a mensagem não é apagada e volta em 60 s. As mensagens seguintes da mesma saga no lote são adiadas (ordem); depois de 5 recebimentos a mensagem vai para a DLQ |
| Mensagem ilegível (JSON inválido, tipo desconhecido) | Log de erro, não é apagada e vai para a DLQ, sem travar outras sagas |
| Resposta repetida | Reconhecida por `processed_message` e descartada (métrica `outcome=duplicate`) |
| Resposta fora de hora | Ignorada e registrada na linha do tempo (`REPLY_IGNORED`). `PagamentoConfirmado` após cancelamento dispara `EstornarPagamento` |
| Passo sem resposta no prazo | `SagaTimeoutJob` (a cada 30 s) compensa conforme o passo (ADR-005) |
| Compensação sem confirmação | Reenvio das pendentes a cada 10 min; após 3 reenvios a saga fica `FAILED` |
| Resposta e prazo ao mesmo tempo | Lock otimista na saga: um vale, e o outro é reavaliado |

## Observabilidade

- **Logs** em JSON (ECS) com `trace.id`, `span.id` e `correlationId` no MDC. O `CorrelationIdFilter` aceita ou
  gera `X-Correlation-Id`, que segue para o envelope de cada mensagem da saga.
- **Traces**: OpenTelemetry com export OTLP para o New Relic (inerte por padrão, ligado pelo deploy). O
  `traceparent` atravessa as filas.
- **Métricas de negócio** (`BusinessMetrics`): `service_order.created`, `service_order.status.duration`,
  `saga.started`, `saga.completed|compensated|failed`, `saga.duration`, `saga.compensation.started`,
  `saga.timeout`, `saga.reply.ignored`, `messaging.outbox.sent|retry|failed`, `messaging.reply.received`.
- Dashboards e alertas (incluindo DLQ com mensagens): plano 09.

## Segurança

| Quem | Como se autentica | Onde é validado |
|---|---|---|
| Atendente, mecânico, admin | JWT HS256 emitido por `POST /os/api/auth/login` (`JWT_SECRET`, igual nos 3 serviços) | No serviço (`JwtAuthenticationFilter`), com regras por perfil em `SecurityConfig` |
| Cliente | JWT emitido pela Lambda após o CPF (`CUSTOMER_JWT_SECRET`) | No Kong (plugin `customer-jwt-auth`) e de novo no serviço |
| Lambda | `X-Internal-Api-Key` | No serviço (`InternalApiKeyAuthenticationFilter`), só para `/api/internal/customers/{cpf}` |

- **CSRF desligado** de propósito: a API é stateless e autentica só por cabeçalho, nunca por cookie, então não
  existe o vetor que o token protegeria. Revisado no SonarCloud (`java:S4502`).
- Senhas com BCrypt; segredos só em variáveis de ambiente (Secret do Kubernetes criado pelo pipeline).
- No cluster: pod sem root, sem token do Kubernetes montado e com sistema de arquivos só de leitura; o RDS só aceita
  conexões do cluster.
