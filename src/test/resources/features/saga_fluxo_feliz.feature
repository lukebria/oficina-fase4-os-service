# language: pt
Funcionalidade: Saga da ordem de serviço - fluxo feliz
  O OS Service orquestra a OS da abertura à finalização, conversando por mensagens com o Execution
  (diagnóstico e execução) e o Billing (orçamento e pagamento).

  Cenário: OS percorre todo o fluxo até a entrega
    Dado que um atendente abriu uma OS
    Então a OS está "RECEBIDA"
    E a saga está "RUNNING" no passo "AGUARDANDO_DIAGNOSTICO"
    E o comando "IniciarDiagnostico" foi enviado

    Quando o Execution responde "DiagnosticoIniciado"
    Então a OS está "EM_DIAGNOSTICO"

    Quando o Execution responde "DiagnosticoConcluido"
    Então o comando "GerarOrcamento" foi enviado
    E a saga está "RUNNING" no passo "AGUARDANDO_ORCAMENTO"

    Quando o Billing responde "OrcamentoGerado"
    Então a OS está "AGUARDANDO_APROVACAO"

    Quando o Billing responde "OrcamentoAprovado"
    Então a OS está "AGUARDANDO_PAGAMENTO"

    Quando o Billing responde "PagamentoConfirmado"
    Então a OS está "AGUARDANDO_PAGAMENTO"
    E o comando "ExecutarServico" foi enviado
    E a saga está "RUNNING" no passo "AGUARDANDO_INICIO_EXECUCAO"

    Quando o Execution responde "ExecucaoIniciada"
    Então a OS está "EM_EXECUCAO"

    Quando o Execution responde "ExecucaoFinalizada"
    Então a OS está "FINALIZADA"
    E a saga está "COMPLETED" no passo "CONCLUIDA"
    E os últimos comandos enviados foram "IniciarDiagnostico, GerarOrcamento, ExecutarServico"

    Quando o atendente registra a entrega
    Então a OS está "ENTREGUE"
