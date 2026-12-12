package br.com.oficina.osservice.messaging.domain.contract;

/** Comandos que o OS Service envia (filas de comando do Billing e do Execution). O nome do tipo na mensagem é o nome simples do record (contrato v1). */
public sealed interface CommandPayload permits
        IniciarDiagnostico,
        CancelarDiagnostico,
        ExecutarServico,
        LiberarReserva,
        GerarOrcamento,
        CancelarOrcamento,
        EstornarPagamento {
}
