package com.example.paylink.BillerCatalog.controller;

import com.example.paylink.BillerCatalog.dto.BillerRequest;
import com.example.paylink.BillerCatalog.dto.BillerResponse;
import com.example.paylink.BillerCatalog.dto.BillerServiceRequest;
import com.example.paylink.BillerCatalog.dto.BillerServiceResponse;
import com.example.paylink.BillerCatalog.service.BillerCatalogService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/billers")
public class BillerController {

    private final BillerCatalogService billerCatalogService;

    public BillerController(BillerCatalogService billerCatalogService) {
        this.billerCatalogService = billerCatalogService;
    }

    // 1. Get all active billers
    @GetMapping
    public ResponseEntity<List<BillerResponse>> getActiveBillers() {

        return ResponseEntity.ok(
                billerCatalogService.getActiveBillers()
        );
    }

    @GetMapping("/all")
    public ResponseEntity<List<BillerResponse>> getAllBillers() {
        return ResponseEntity.ok(billerCatalogService.getAllBillers());
    }

    @GetMapping("/{billerId}/services/all")
    public ResponseEntity<List<BillerServiceResponse>> getAllServicesByBillerId(
            @PathVariable String billerId) {
        return ResponseEntity.ok(billerCatalogService.getAllServicesByBillerId(billerId));
    }

    // 2. Get all active services for a specific biller
    @GetMapping("/{billerId}/services")
    public ResponseEntity<List<BillerServiceResponse>> getServicesByBillerId(
            @PathVariable String billerId) {

        return ResponseEntity.ok(
                billerCatalogService.getServicesByBillerId(billerId)
        );
    }

    // 3. Add a new biller
    @PostMapping
    public ResponseEntity<BillerResponse> addBiller(
            @Valid @RequestBody BillerRequest request) {

        BillerResponse response =
                billerCatalogService.addBiller(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // 4. Update an existing biller
    @PutMapping("/{billerId}")
    public ResponseEntity<BillerResponse> updateBiller(
            @PathVariable String billerId,
            @Valid @RequestBody BillerRequest request) {

        return ResponseEntity.ok(
                billerCatalogService.updateBiller(billerId, request)
        );
    }

    // 5. Disable a biller
    @PatchMapping("/{billerId}/disable")
    public ResponseEntity<Void> disableBiller(
            @PathVariable String billerId) {

        billerCatalogService.disableBiller(billerId);

        return ResponseEntity.noContent().build();
    }

    // 6. Add a new service
    @PostMapping("/services")
    public ResponseEntity<BillerServiceResponse> addService(
            @Valid @RequestBody BillerServiceRequest request) {

        BillerServiceResponse response =
                billerCatalogService.addService(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // 7. Update an existing service
    @PutMapping("/services/{serviceId}")
    public ResponseEntity<BillerServiceResponse> updateService(
            @PathVariable String serviceId,
            @Valid @RequestBody BillerServiceRequest request) {

        return ResponseEntity.ok(
                billerCatalogService.updateService(serviceId, request)
        );
    }

    // 8. Disable a service
    @PatchMapping("/services/{serviceId}/disable")
    public ResponseEntity<Void> disableService(
            @PathVariable String serviceId) {

        billerCatalogService.disableService(serviceId);

        return ResponseEntity.noContent().build();
    }
}
