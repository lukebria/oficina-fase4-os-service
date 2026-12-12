# language: pt
Funcionalidade: Saga da ordem de serviço - compensações
  Quando algo dá errado, a saga desfaz o que já foi feito, na ordem inversa, e só termina quando cada
  compensação é confirmada pelo serviço que a executou.

  Contexto:
    Dado que um atendente abriu uma OS
    E o Execution responde "DiagnosticoIniciado"
    E o Execution responde "DiagnosticoConcluido"
    E o Billing responde "OrcamentoGerado"

  Cenário: Cliente recusa o orçamento
    Quando o Billing responde "OrcamentoRecusado"
    Então a OS está "RECUSADA"
    E a saga está "COMPENSATING" no passo "COMPENSANDO"
    E os últimos comandos enviados foram "CancelarOrcamento, CancelarDiagnostico"
    Quando o Billing responde "OrcamentoCancelado"
    Então a saga está "COMPENSATING"
    Quando o Execution responde "DiagnosticoCancelado"
    Então a saga está "COMPENSATED"

  Cenário: Pagamento recusado pelo Mercado Pago
    Dado o Billing responde "OrcamentoAprovado"
    Quando o Billing responde "PagamentoRecusado" com motivo "RECUSADO"
    Então a OS está "CANCELADA"
    E os últimos comandos enviados foram "CancelarOrcamento, CancelarDiagnostico"
    Quando o Billing responde "OrcamentoCancelado"
    E o Execution responde "DiagnosticoCancelado"
    Então a saga está "COMPENSATED"

  Cenário: Cliente não paga dentro do prazo
    Dado o Billing responde "OrcamentoAprovado"
    Quando o prazo do passo atual vence
    Então a OS está "CANCELADA"
    E a linha do tempo registra um prazo vencido
    E os últimos comandos enviados foram "CancelarOrcamento, CancelarDiagnostico"

  Cenário: Peça sem estoque depois do pagamento
    Dado o Billing responde "OrcamentoAprovado"
    E o Billing responde "PagamentoConfirmado"
    Quando o Execution responde "ExecucaoFalhou" com motivo "SEM_ESTOQUE"
    Então a OS está "CANCELADA"
    E os últimos comandos enviados foram "LiberarReserva, EstornarPagamento, CancelarOrcamento"
    Quando o Execution responde "ReservaLiberada"
    E o Billing responde "PagamentoEstornado"
    E o Billing responde "OrcamentoCancelado"
    Então a saga está "COMPENSATED"

  Cenário: Pagamento confirmado depois do cancelamento é estornado
    Dado o Billing responde "OrcamentoAprovado"
    E o prazo do passo atual vence
    E o Billing responde "OrcamentoCancelado"
    E o Execution responde "DiagnosticoCancelado"
    E a saga está "COMPENSATED"
    Quando o Billing responde "PagamentoConfirmado"
    Então o comando "EstornarPagamento" foi enviado
    E a saga está "COMPENSATING"
    E a OS está "CANCELADA"
    Quando o Billing responde "PagamentoEstornado"
    Então a saga está "COMPENSATED"

  Cenário: Compensação nunca confirmada leva a saga a falhar
    Dado o Billing responde "OrcamentoRecusado"
    Quando o prazo da compensação vence 3 vezes
    Então a saga está "COMPENSATING"
    E o comando "CancelarDiagnostico" foi enviado 4 vezes
    Quando o prazo da compensação vence 1 vez
    Então a saga está "FAILED"
    E nenhum comando novo foi enviado
