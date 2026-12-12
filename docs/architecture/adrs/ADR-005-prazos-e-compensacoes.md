# ADR-005 — Prazos por passo e compensações confirmadas

| | |
|---|---|
| **Status** | Aceito (plano 04.4) |
| **Data** | 2026-12-12 |

## Contexto

Uma saga pode ficar parada para sempre: o cliente não aprova o orçamento, o pagamento não chega, o Execution está
fora do ar. Compensar também pode falhar: o comando de compensação se perde ou o serviço não responde. Além disso,
podem chegar respostas fora de hora (repetidas, atrasadas, de um passo já superado).

## Decisão

- **Prazo por passo** (decisão 17), configurável por variável de ambiente para a demonstração:

  | Passo | Prazo | Ao vencer |
  |---|---|---|
  | Aguardando diagnóstico | 48 h | Cancela o diagnóstico |
  | Aguardando orçamento | 5 min | Cancela orçamento e diagnóstico |
  | Aguardando aprovação | 7 dias | Cancela orçamento e diagnóstico |
  | Aguardando pagamento | 48 h | Cancela orçamento e diagnóstico |
  | Aguardando início da execução | 10 min | Libera a reserva, estorna o pagamento e cancela o orçamento |
  | Compensando | 10 min | Reenvia as compensações pendentes (até 3 vezes) e depois marca `FAILED` |

- **Compensações em ordem inversa, enviadas juntas e confirmadas uma a uma**: cada comando de compensação tem uma
  resposta de confirmação (`CancelarOrcamento` → `OrcamentoCancelado` etc.). A saga só fica `COMPENSATED` quando
  todas chegam. Billing e Execution confirmam **sempre**, mesmo quando não havia nada a desfazer, e tratam o comando
  de forma idempotente por `osId`.
- **Gatilhos de compensação**: orçamento recusado (OS `RECUSADA`); pagamento recusado ou expirado, falha na execução
  ou prazo vencido (OS `CANCELADA`).
- **Resposta fora de hora**: é ignorada sem exceção, para não ir para a DLQ à toa, e fica registrada na linha do
  tempo. A exceção é **`PagamentoConfirmado` com a saga já cancelada**: o orquestrador envia `EstornarPagamento`,
  para o cliente não ficar cobrado por um serviço cancelado.
- **Concorrência**: resposta e prazo vencido podem chegar juntos para a mesma saga. O lock otimista (`@Version`) faz
  só um deles valer, e o outro é reavaliado na próxima varredura (a cada 30 s).
- **Status da OS** guiado pela saga (decisão 16): `EM_DIAGNOSTICO` com `DiagnosticoIniciado` e `EM_EXECUCAO` só com
  `ExecucaoIniciada`, depois da reserva das peças.

## Alternativas consideradas

- **Sem prazo**: sagas presas indefinidamente, sem como o atendimento saber o que houve.
- **Compensação "dispara e esquece"**: mais simples, mas um comando perdido deixaria orçamento ou reserva pendurados
  sem ninguém saber.

## Consequências

- `FAILED` significa intervenção manual: a linha do tempo da saga mostra o que ficou sem confirmação.
- Os cenários BDD cobrem fluxo feliz, recusa de orçamento, recusa de pagamento, prazo vencido, falta de estoque,
  pagamento após cancelamento, compensação sem confirmação, resposta repetida e resposta fora de hora.
