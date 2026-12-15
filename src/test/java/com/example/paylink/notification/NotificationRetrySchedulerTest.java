package com.example.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.example.paylink.notification.service.NotificationRetryScheduler;
import com.example.paylink.notification.service.NotificationService;
import org.junit.jupiter.api.Test;

class NotificationRetrySchedulerTest {

    @Test
    void shouldInvokeRetryAndSwallowExceptions() {
        NotificationService notificationService = mock(NotificationService.class);
        NotificationRetryScheduler scheduler = new NotificationRetryScheduler(notificationService);

        scheduler.pollAndRetry();
        verify(notificationService).retryFailedNotifications();

        doThrow(new RuntimeException("DB down"))
                .when(notificationService).retryFailedNotifications();

        assertDoesNotThrow(scheduler::pollAndRetry);
        verify(notificationService, org.mockito.Mockito.times(2)).retryFailedNotifications();
    }
}
