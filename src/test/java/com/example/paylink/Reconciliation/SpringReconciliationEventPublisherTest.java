package com.example.paylink.Reconciliation;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SpringReconciliationEventPublisherTest {

    private final List<Object> published = new ArrayList<>();

    // hand-written fake: ApplicationEventPublisher has one abstract method, publishEvent(Object)
    private final ApplicationEventPublisher fakeSpringPublisher = published::add;

    private final SpringReconciliationEventPublisher publisher =
            new SpringReconciliationEventPublisher(fakeSpringPublisher);

    // ---- 1: forwards the same object ----

    @Test
    void publish_forwardsExactlyTheSameEventObject() {
        ReconciliationCompleted event =
                new ReconciliationCompleted("ELECTRO", LocalDate.of(2026, 12, 17), 3, 1);

        publisher.publish(event);

        assertThat(published).hasSize(1);
        assertThat(published.get(0)).isSameAs(event);
    }

    @Test
    void publish_twoEvents_forwardsBothInOrder() {
        ReconciliationCompleted first = new ReconciliationCompleted("ELECTRO", LocalDate.of(2026, 12, 17), 3, 1);
        ReconciliationCompleted second = new ReconciliationCompleted("AQUA", LocalDate.of(2026, 12, 17), 0, 0);

        publisher.publish(first);
        publisher.publish(second);

        assertThat(published).hasSize(2);
        assertThat(published.get(0)).isSameAs(first);
        assertThat(published.get(1)).isSameAs(second);
    }

    // ---- 3: null event ----

    @Test
    void publish_nullEvent_throwsIllegalArgumentExceptionAndForwardsNothing() {
        assertThatThrownBy(() -> publisher.publish(null))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(published).isEmpty();
    }
}