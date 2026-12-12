# ADR-001 — Saga orquestrada, com o orquestrador no OS Service

| | |
|---|---|
| **Status** | Aceito (implementado no plano 04, passo 4) |
| **Data** | 2026-11-29 (decisão) · 2026-12-12 (implementação) |

## Contexto

Na Fase 4 o monolito vira 3 serviços: **OS** (ordem de serviço, cadastros, atendimento), **Billing** (orçamento,
aprovação e pagamento) e **Execution** (diagnóstico, peças e execução). O fluxo de uma OS atravessa os três numa
ordem rígida: abrir → diagnóstico → orçamento → aprovação → pagamento → execução → finalização. Cada serviço tem o
próprio banco, então não existe transação distribuída: se um passo falha, os anteriores precisam ser desfeitos por
**compensação**. O enunciado pede Saga orquestrada ou coreografada, com a escolha justificada.

## Decisão

**Saga orquestrada**, com o orquestrador dentro do **OS Service**:
- o estado da saga fica persistido (`saga_instance`) ao lado da OS, com passo atual, prazo, compensações pendentes e
  linha do tempo (`saga_step_history`);
- o orquestrador envia **comandos** (filas de comando do Billing e do Execution) e recebe **respostas** numa fila só
  dele (`os-saga-replies`);
- a máquina de estados é domínio puro (`SagaInstance`), testada sem Spring, e decide também as compensações.

## Alternativas consideradas

- **Coreografia** (cada serviço reage a eventos dos outros): menos acoplamento a um ponto central, mas a ordem do
  fluxo e a lógica de compensação ficariam espalhadas pelos 3 serviços. Cada um precisaria saber o que desfazer
  quando *outro* falha, e responder "em que passo está a OS 42?" exigiria juntar eventos de 3 bancos.
- **Orquestrador num serviço próprio**: separaria responsabilidades, mas seria um 4º deploy e um 4º banco no
  Learner Lab, e o estado da saga ficaria longe da OS, que é justamente o que ele conduz.

## Justificativa

- **O fluxo tem ordem rígida e compensações que dependem do passo**: recusar o orçamento desfaz orçamento e
  diagnóstico; falhar a execução libera a reserva, estorna o pagamento e cancela o orçamento. Isso cabe numa máquina
  de estados num lugar só, e não em regras espalhadas.
- **Visibilidade**: `GET /os/api/sagas/{osId}` mostra estado, passo, prazo, compensações pendentes e a linha do tempo
  completa, que é o que o vídeo da entrega precisa mostrar.
- **O OS Service já é o dono da OS e do status**: com o orquestrador aqui, a mudança de status e a decisão da saga
  ficam na mesma transação, junto com os comandos gravados no outbox (ADR-002).
- **Prazos** (ADR-005) só funcionam bem com um dono central que saiba o que está esperando.

## Consequências

- O OS Service conhece todos os comandos e respostas (contratos v1, ADR-004). Billing e Execution não se conhecem e
  só respondem ao orquestrador.
- O orquestrador é ponto de coordenação, mas não de falha síncrona: as mensagens ficam nas filas enquanto ele está
  fora do ar, e o outbox garante o envio quando ele volta.
- Mudanças de fluxo se concentram em `SagaInstance` e nos cenários BDD (`src/test/resources/features/`).
