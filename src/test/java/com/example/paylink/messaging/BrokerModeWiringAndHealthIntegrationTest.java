package com.example.paylink.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.paylink.Reconciliation.ReconciliationEventPublisher;
import com.example.paylink.Reconciliation.SpringReconciliationEventPublisher;
import com.example.paylink.Reconciliation.integration.RabbitReconciliationEventConsumer;
import com.example.paylink.Reconciliation.integration.RabbitReconciliationEventPublisher;
import com.example.paylink.notification.event.PaymentOutcomeEvent;
import com.example.paylink.notification.listener.PaymentOutcomeNotificationListener;
import com.example.paylink.notification.messaging.RabbitPaymentOutcomeConsumer;
import com.example.paylink.notification.messaging.RabbitPaymentOutcomePublisher;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@SpringBootTest(properties = {
        "paylink.messaging.broker.enabled=true",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "management.health.rabbit.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BrokerModeWiringAndHealthIntegrationTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private ReconciliationEventPublisher reconciliationEventPublisher;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ConnectionFactory connectionFactory;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    @Test
    void brokerModeActivatesRabbitBeansAndDisablesInMemoryRelays() throws NoSuchMethodException {
        assertTrue(context.containsBean("paylinkEventsExchange"));
        assertTrue(context.containsBean("notificationsQueue"));
        assertTrue(context.containsBean("notificationsDeadLetterQueue"));
        assertTrue(context.containsBean("reconciliationQueue"));
        assertTrue(context.containsBean("reconciliationDeadLetterQueue"));

        assertNotNull(context.getBean(RabbitPaymentOutcomePublisher.class));
        assertNotNull(context.getBean(RabbitPaymentOutcomeConsumer.class));
        assertNotNull(context.getBean(RabbitReconciliationEventConsumer.class));
        assertEquals(RabbitReconciliationEventPublisher.class, reconciliationEventPublisher.getClass());

        assertTrue(context.getBeansOfType(PaymentOutcomeNotificationListener.class).isEmpty());
        assertTrue(context.getBeansOfType(SpringReconciliationEventPublisher.class).isEmpty());

        Method publishAfterCommit = RabbitPaymentOutcomePublisher.class
                .getMethod("publishAfterCommit", PaymentOutcomeEvent.class);
        TransactionalEventListener annotation =
                publishAfterCommit.getAnnotation(TransactionalEventListener.class);
        assertNotNull(annotation);
        assertEquals(TransactionPhase.AFTER_COMMIT, annotation.phase());
        assertFalse(annotation.fallbackExecution());
    }

    @Test
    void actuatorHealthEndpointIsExposedAndUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
