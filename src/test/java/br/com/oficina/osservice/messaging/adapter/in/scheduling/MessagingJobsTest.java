package br.com.oficina.osservice.messaging.adapter.in.scheduling;

import br.com.oficina.osservice.messaging.application.MessagingHousekeeping;
import br.com.oficina.osservice.messaging.application.OutboxRelay;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MessagingJobsTest {
    private final OutboxRelay relay = mock(OutboxRelay.class);
    private final MessagingHousekeeping housekeeping = mock(MessagingHousekeeping.class);
    private final MessagingJobs jobs = new MessagingJobs(relay, housekeeping);

    @Test
    void shouldDelegateToRelayAndHousekeeping() {
        jobs.relayOutbox();
        jobs.purge();

        verify(relay).relayBatch();
        verify(housekeeping).purge();
    }
}
