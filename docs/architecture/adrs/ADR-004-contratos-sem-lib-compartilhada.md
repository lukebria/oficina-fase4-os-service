# ADR-004 — Contratos de mensagem v1 duplicados por repositório, sem biblioteca compartilhada

| | |
|---|---|
| **Status** | Aceito (plano 04.3) |
| **Data** | 2026-12-12 |

## Contexto

Os 3 serviços trocam 7 comandos, 14 respostas e 1 evento. Eles ficam em repositórios separados, com pipelines
independentes (exigência do enunciado), e os contratos precisam de uma referência única.

## Decisão

- Catálogo **v1** documentado em [`docs/contracts/`](../../contracts/README.md): envelope (`messageId`, `sagaId`,
  `correlationId`, `type`, `version`, `occurredAt`, `payload`), regras e um JSON de exemplo por mensagem.
- Cada serviço mantém **a própria cópia** dos records e dos exemplos, **sem biblioteca compartilhada**.
- **Leitor tolerante**: campos desconhecidos são ignorados. Um campo novo e opcional não muda a `version`; uma mudança
  incompatível vira `version: 2`.
- Os exemplos JSON são testados: `MessageContractsTest` lê cada arquivo e confere que o OS sabe interpretá-lo, e os
  cenários BDD usam esses mesmos arquivos para simular Billing e Execution.

## Alternativas consideradas

- **Biblioteca compartilhada** (jar com os records): uma fonte só, mas acopla os builds e as versões dos 3
  serviços. Uma mudança obrigaria a publicar a lib e atualizar todos ao mesmo tempo, que é o acoplamento que
  microsserviços tentam evitar.
- **Schema registry** (JSON Schema, Avro): mais rigor, mas uma peça a mais para operar no Lab.

## Consequências

- Duplicação controlada: os exemplos JSON são a referência, e os testes de contrato de cada serviço detectam
  divergências.
- Evolução por versão no envelope: campos opcionais entram sem quebrar ninguém, e o que for incompatível fica explícito.
