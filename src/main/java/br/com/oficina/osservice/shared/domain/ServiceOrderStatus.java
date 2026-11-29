package br.com.oficina.osservice.shared.domain;

/**
 * Status da OS. Fonte da verdade: OS Service. Na Fase 4 as transições até {@code FINALIZADA} são conduzidas pelo
 * orquestrador da saga (plano 07); {@code AGUARDANDO_PAGAMENTO} e {@code CANCELADA} são novos nesta fase.
 */
public enum ServiceOrderStatus {
    RECEBIDA,
    EM_DIAGNOSTICO,
    AGUARDANDO_APROVACAO,
    AGUARDANDO_PAGAMENTO,
    EM_EXECUCAO,
    FINALIZADA,
    ENTREGUE,
    RECUSADA,
    CANCELADA;

    public boolean isTerminal() {
        return this == ENTREGUE || this == RECUSADA || this == CANCELADA;
    }
}
