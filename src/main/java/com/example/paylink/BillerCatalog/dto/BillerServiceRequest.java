
package com.example.paylink.BillerCatalog.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record BillerServiceRequest(

        @NotBlank(message = "Biller ID is required")
        String billerId,

        @NotBlank(message = "Service name is required")
        @Size(max = 100, message = "Service name must not exceed 100 characters")
        String name,

        @NotBlank(message = "Required input fields must be specified")
        String requiredInputFields,

        @DecimalMin(value = "5.00",
                message = "Minimum payment cannot be less than 5 EGP")
        @DecimalMax(value = "10000.00",
                message = "Minimum payment cannot exceed 10000 EGP")
        BigDecimal minPayment,

        @DecimalMin(value = "5.00",
                message = "Maximum payment cannot be less than 5 EGP")
        @DecimalMax(value = "10000.00",
                message = "Maximum payment cannot exceed 10000 EGP")
        BigDecimal maxPayment,

        boolean inquirySupported,

        Boolean enabled

) {}
