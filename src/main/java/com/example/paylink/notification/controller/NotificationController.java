package com.example.paylink.notification.controller;

import com.example.paylink.notification.dto.NotificationResponse;
import com.example.paylink.notification.service.NotificationService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only notification lookup endpoints for verifying SMS/Push/Email dispatch and retry states
 * (FR-22, FR-23).
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping("/payment/{paymentId}")
    public List<NotificationResponse> getByPaymentId(@PathVariable String paymentId) {
        return notificationService.getNotificationsByPaymentId(paymentId);
    }

    @GetMapping("/customer/{customerId}")
    public List<NotificationResponse> getByCustomerId(@PathVariable String customerId) {
        return notificationService.getNotificationsByCustomerId(customerId);
    }
}
