# language: pt
Funcionalidade: Saga da ordem de serviço - mensagens repetidas e fora de hora
  Uma resposta repetida (mesmo messageId) é descartada sem efeito, e uma resposta que não corresponde ao passo
  atual é ignorada e registrada na linha do tempo, sem mudar a OS.

  Cenário: Resposta repetida não tem efeito
    Dado que um atendente abriu uma OS
    E o Execution responde "DiagnosticoConcluido"
    Quando a mesma resposta chega de novo
    Então nenhum comando novo foi enviado
    E o comando "GerarOrcamento" foi enviado 1 vez
    E a saga está "RUNNING" no passo "AGUARDANDO_ORCAMENTO"

  Cenário: Resposta fora de hora é ignorada
    Dado que um atendente abriu uma OS
    E o Execution responde "DiagnosticoIniciado"
    Quando o Execution responde "ExecucaoFinalizada"
    Então a OS está "EM_DIAGNOSTICO"
    E a saga está "RUNNING" no passo "AGUARDANDO_DIAGNOSTICO"
    E nenhum comando novo foi enviado
    E a linha do tempo registra a resposta "ExecucaoFinalizada" como ignorada
