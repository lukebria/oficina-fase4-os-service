package br.com.oficina.osservice.saga.domain;

/** Passo em que a saga está esperando algo (resposta de outro serviço ou ação do cliente). */
public enum SagaStep {
    AGUARDANDO_DIAGNOSTICO,
    AGUARDANDO_ORCAMENTO,
    AGUARDANDO_APROVACAO,
    AGUARDANDO_PAGAMENTO,
    AGUARDANDO_INICIO_EXECUCAO,
    EM_EXECUCAO,
    CONCLUIDA,
    COMPENSANDO
}
