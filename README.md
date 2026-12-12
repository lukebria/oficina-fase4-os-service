# oficina-fase4-os-service

[![Quality Gate](https://sonarcloud.io/api/project_badges/measure?project=lukebria_oficina-fase4-os-service&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=lukebria_oficina-fase4-os-service) [![Coverage](https://sonarcloud.io/api/project_badges/measure?project=lukebria_oficina-fase4-os-service&metric=coverage)](https://sonarcloud.io/summary/new_code?id=lukebria_oficina-fase4-os-service) [![Bugs](https://sonarcloud.io/api/project_badges/measure?project=lukebria_oficina-fase4-os-service&metric=bugs)](https://sonarcloud.io/summary/new_code?id=lukebria_oficina-fase4-os-service) [![Code Smells](https://sonarcloud.io/api/project_badges/measure?project=lukebria_oficina-fase4-os-service&metric=code_smells)](https://sonarcloud.io/summary/new_code?id=lukebria_oficina-fase4-os-service)

Microsservico de Ordem de Servico e orquestrador da Saga (Java/Spring Boot, PostgreSQL) - Tech Challenge Fase 4 POSTECH-FIAP

> Repositório em construção (Tech Challenge Fase 4, 12SOAT). Arquitetura, estratégia de Saga, stack,
> execução, deploy, cobertura de testes e Swagger/Postman serão documentados aqui.

## Qualidade de código (SonarCloud)

A análise roda no CI a cada Pull Request. Assim que o pipeline de CI estiver ativo, o quality gate e a cobertura
mínima de **80%** passam a ser checagens obrigatórias para o merge. Até a primeira análise, os badges aparecem vazios.

- Painel do projeto: https://sonarcloud.io/project/overview?id=lukebria_oficina-fase4-os-service
- Organização: `2026-oficina-mvp-pos-fiap` · Chave do projeto: `lukebria_oficina-fase4-os-service`

## Mensageria (SQS/SNS FIFO)

O OS Service orquestra a saga trocando mensagens com o Billing e o Execution: transactional outbox para publicar,
fila `os-saga-replies` para receber, consumo idempotente e `traceparent` nos atributos. Envelope, filas, regras e
um exemplo de cada mensagem em [`docs/contracts/`](docs/contracts/README.md). Desligada por padrão
(`MESSAGING_ENABLED=false`): local e nos testes nada precisa da AWS.

## Infra própria (Terraform)

RDS PostgreSQL (senha no Secrets Manager), fila de respostas SQS FIFO com DLQ e tópico SNS FIFO por ambiente, em
[`infra/`](infra/README.md). Validada no CI (`fmt` e `validate`, sem credenciais) e analisada pelo SonarCloud;
`plan`/`apply` pelo workflow `Infra (Terraform)` e destroy pelo `Destroy (infra do OS Service)`.

## Fluxo de branches
`feat/*` → `homolog` → `master` (PR obrigatório; `master` protegida).
