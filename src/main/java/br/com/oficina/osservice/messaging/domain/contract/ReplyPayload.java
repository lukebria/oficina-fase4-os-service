package br.com.oficina.osservice.messaging.domain.contract;

/** Respostas que o OS Service recebe na fila {@code os-saga-replies}. O nome do tipo na mensagem é o nome simples do record (contrato v1). */
public sealed interface ReplyPayload permits
        DiagnosticoIniciado,
        DiagnosticoConcluido,
        DiagnosticoCancelado,
        ExecucaoIniciada,
        ExecucaoFinalizada,
        ExecucaoFalhou,
        ReservaLiberada,
        OrcamentoGerado,
        OrcamentoAprovado,
        OrcamentoRecusado,
        PagamentoConfirmado,
        PagamentoRecusado,
        OrcamentoCancelado,
        PagamentoEstornado {
}
