package com.example.paylink.BillerIntegration.controller;

import com.example.paylink.BillerIntegration.dto.CallbackResponse;
import com.example.paylink.BillerIntegration.dto.TopUpNetCallbackRequest;
import com.example.paylink.BillerIntegration.service.TopUpNetCallbackService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/biller-integration/callbacks")
public class TopUpNetCallbackController {
    private final TopUpNetCallbackService callbackService;
    public TopUpNetCallbackController(TopUpNetCallbackService callbackService) { this.callbackService = callbackService; }
    @PostMapping("/topupnet")
    public ResponseEntity<CallbackResponse> receive(@Valid @RequestBody TopUpNetCallbackRequest request) {
        return ResponseEntity.ok(callbackService.accept(request));
    }
}
