package br.com.oficina.osservice.saga.adapter.in.web;

import br.com.oficina.osservice.saga.application.port.in.SagaQueryUseCase.SagaView;
import br.com.oficina.osservice.saga.domain.SagaHistoryEntry;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Estado da saga de uma OS, para a demonstração. */
public record SagaResponseDto(
        UUID sagaId,
        Long osId,
        String osStatus,
        String state,
        String currentStep,
        Instant deadlineAt,
        List<String> pendingCompensations,
        int compensationAttempts,
        String failureReason,
        Instant createdAt,
        Instant finishedAt,
        List<HistoryDto> history
) {
    /** Um evento da linha do tempo. */
    public record HistoryDto(Instant at, String kind, String messageType, String detail) {
        static HistoryDto from(SagaHistoryEntry entry) {
            return new HistoryDto(entry.occurredAt(), entry.kind().name(), entry.messageType(), entry.detail());
        }
    }

    public static SagaResponseDto from(SagaView view) {
        var saga = view.saga();
        return new SagaResponseDto(saga.getId(), saga.getServiceOrderId(),
                view.orderStatus() == null ? null : view.orderStatus().name(), saga.getState().name(),
                saga.getStep().name(), saga.getDeadlineAt(),
                saga.getPendingCompensations().stream().map(Enum::name).toList(), saga.getCompensationAttempts(),
                saga.getFailureReason(), saga.getCreatedAt(), saga.getFinishedAt(),
                view.history().stream().map(HistoryDto::from).toList());
    }
}
