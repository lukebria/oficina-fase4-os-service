# ADR-002 — SQS/SNS FIFO com outbox transacional e consumidor idempotente

| | |
|---|---|
| **Status** | Aceito (implementado no plano 04, passo 3) |
| **Data** | 2026-12-12 |

## Contexto

O orquestrador (ADR-001) troca comandos e respostas com Billing e Execution. Gravar a mudança de estado no banco e
publicar a mensagem são duas operações em sistemas diferentes: se a aplicação cair entre as duas, ou o banco diz que
o comando foi enviado e ele não foi, ou o comando sai e a mudança se perde. Além disso, o SQS entrega **pelo menos
uma vez**, então uma mesma resposta pode chegar duas vezes.

## Decisão

- **Amazon SQS FIFO** para comandos e respostas e **SNS FIFO** para o evento `OrdemServicoStatusAlterado`:
  `MessageGroupId = sagaId` (ordem garantida por saga) e `MessageDeduplicationId = messageId`.
- **Transactional outbox**: os comandos e eventos são gravados na tabela `outbox` na **mesma transação** da mudança
  de estado. Um relay agendado (`OutboxRelay`) publica o que está pendente, com `FOR UPDATE SKIP LOCKED` (várias
  réplicas sem duplicar), respeitando a ordem por grupo e com backoff exponencial de 2 s até 5 min. Depois de 10
  tentativas a mensagem fica `FAILED`.
- **Consumidor idempotente**: cada resposta processada grava o `messageId` em `processed_message` na mesma
  transação do efeito; uma repetição é reconhecida e descartada.
- Falhas no consumo: a mensagem não é apagada e volta depois do visibility timeout (60 s). Depois de 5 recebimentos
  vai para a **DLQ** (`os-saga-replies-<env>-dlq.fifo`). Mensagem ilegível também vai para a DLQ, sem travar as
  outras sagas.
- Cliente: **AWS SDK v2** direto (sem Spring Cloud AWS, de compatibilidade incerta com o Spring Boot 4).

## Alternativas consideradas

- **SQS Standard** (recomendação inicial): mais vazão e mais barato, com a ordem garantida pelo próprio
  orquestrador. Foi preterida pela FIFO, que dá ordem por saga e deduplicação nativas e simplifica o raciocínio dos
  3 serviços. A vazão da FIFO sobra para o volume de uma oficina.
- **Publicar direto do caso de uso** (sem outbox): mais simples, mas perde ou duplica mensagens quando a aplicação
  cai entre o commit e o envio.
- **Kafka / MSK**: custo e operação muito acima do necessário no Learner Lab.

## Consequências

- Entrega **pelo menos uma vez** de ponta a ponta, com efeito **exatamente uma vez** graças à idempotência dos dois
  lados (o contrato exige que Billing e Execution também deduplicam por `messageId` e tratem as compensações por
  `osId`).
- Latência de até ~1 s entre o commit e o envio (intervalo do relay), aceitável para o fluxo da OS.
- Tabelas `outbox` e `processed_message` precisam de limpeza: `MessagingHousekeeping` apaga enviados com mais de 7
  dias e processados com mais de 14.
