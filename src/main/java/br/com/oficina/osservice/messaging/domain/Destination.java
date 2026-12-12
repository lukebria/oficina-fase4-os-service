package br.com.oficina.osservice.messaging.domain;

/**
 * Destino lógico de uma mensagem. O nome físico (fila ou tópico FIFO) é montado pelo adapter de transporte com o
 * ambiente: {@code oficina-fase4-<logicalName>-<env>.fifo}.
 */
public enum Destination {
    EXECUTION_COMMANDS("execution-commands", Kind.QUEUE),
    BILLING_COMMANDS("billing-commands", Kind.QUEUE),
    OS_SAGA_REPLIES("os-saga-replies", Kind.QUEUE),
    OS_EVENTS("os-events", Kind.TOPIC);

    /** Fila SQS ou tópico SNS. */
    public enum Kind { QUEUE, TOPIC }

    private final String nameSuffix;
    private final Kind destinationKind;

    Destination(String logicalName, Kind kind) {
        this.nameSuffix = logicalName;
        this.destinationKind = kind;
    }

    public String logicalName() {
        return nameSuffix;
    }

    public Kind kind() {
        return destinationKind;
    }
}
