package com.example.paylink.admin.controller;

import com.example.paylink.admin.dto.FeeRuleResponse;
import com.example.paylink.admin.dto.LimitsConfigResponse;
import com.example.paylink.admin.dto.PromotionResponse;
import com.example.paylink.admin.dto.UpdateFeeRuleRequest;
import com.example.paylink.admin.dto.UpdateLimitsConfigRequest;
import com.example.paylink.admin.dto.UpdatePromotionRequest;
import com.example.paylink.admin.service.AdminConfigService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin endpoints to edit fee rules, promotions, and transaction/velocity limits without
 * redeploying (FR-24).
 */
@RestController
@RequestMapping("/api/admin/config")
public class AdminConfigController {

    private final AdminConfigService adminConfigService;

    public AdminConfigController(AdminConfigService adminConfigService) {
        this.adminConfigService = adminConfigService;
    }

    @GetMapping("/fees")
    public List<FeeRuleResponse> listFeeRules() {
        return adminConfigService.listFeeRules();
    }

    @PutMapping("/fees/{serviceCategory}")
    public FeeRuleResponse updateFeeRule(
            @PathVariable String serviceCategory,
            @Valid @RequestBody UpdateFeeRuleRequest request) {
        return adminConfigService.updateFeeRule(serviceCategory, request);
    }

    @GetMapping("/promotion")
    public PromotionResponse getPromotion() {
        return adminConfigService.getPromotion();
    }

    @PutMapping("/promotion")
    public PromotionResponse updatePromotion(@Valid @RequestBody UpdatePromotionRequest request) {
        return adminConfigService.updatePromotion(request);
    }

    @GetMapping("/limits")
    public LimitsConfigResponse getLimits() {
        return adminConfigService.getLimits();
    }

    @PutMapping("/limits")
    public LimitsConfigResponse updateLimits(@Valid @RequestBody UpdateLimitsConfigRequest request) {
        return adminConfigService.updateLimits(request);
    }
}
