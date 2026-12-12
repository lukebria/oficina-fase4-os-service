package br.com.oficina.osservice.saga.domain;

/**
 * Estado da saga. {@code COMPENSATED} é um desfecho de negócio (recusa, falta de estoque, prazo vencido) com tudo
 * desfeito e confirmado; {@code FAILED} significa que a compensação não foi confirmada e exige intervenção.
 */
public enum SagaState {
    RUNNING,
    COMPENSATING,
    COMPLETED,
    COMPENSATED,
    FAILED;

    public boolean isFinished() {
        return this == COMPLETED || this == COMPENSATED || this == FAILED;
    }
}
