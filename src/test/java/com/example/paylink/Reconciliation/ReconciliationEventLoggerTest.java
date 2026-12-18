package com.example.paylink.Reconciliation;

import org.junit.jupiter.api.Test;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.AnnotatedElementUtils;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReconciliationEventLoggerTest {

    private final ReconciliationEventLogger logger = new ReconciliationEventLogger();

    // ---- 2: does not throw ----

    @Test
    void onReconciliationCompleted_normalEvent_doesNotThrow() {
        ReconciliationCompleted event =
                new ReconciliationCompleted("ELECTRO", LocalDate.of(2026, 12, 17), 3, 1);

        assertThatCode(() -> logger.onReconciliationCompleted(event)).doesNotThrowAnyException();
    }

    @Test
    void onReconciliationCompleted_zeroCounts_doesNotThrow() {
        ReconciliationCompleted event =
                new ReconciliationCompleted("AQUA", LocalDate.of(2026, 12, 17), 0, 0);

        assertThatCode(() -> logger.onReconciliationCompleted(event)).doesNotThrowAnyException();
    }

    // ---- 3: null event ----

    @Test
    void onReconciliationCompleted_nullEvent_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> logger.onReconciliationCompleted(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---- wiring: Spring finds the listener through the annotation ----

    @Test
    void onReconciliationCompleted_isAnnotatedAsListenerOfReconciliationCompleted() throws NoSuchMethodException {
        Method method = ReconciliationEventLogger.class
                .getMethod("onReconciliationCompleted", ReconciliationCompleted.class);

        EventListener annotation =
                AnnotatedElementUtils.findMergedAnnotation(method, EventListener.class);

        assertThat(annotation).isNotNull();
        assertThat(Arrays.asList(annotation.classes())).contains(ReconciliationCompleted.class);
    }
}