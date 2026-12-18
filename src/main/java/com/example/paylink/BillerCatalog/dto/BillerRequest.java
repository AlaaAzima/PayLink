package com.example.paylink.BillerCatalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record BillerRequest(

        @NotBlank(message = "Biller name is required")
        @Size(max = 100, message = "Biller name must not exceed 100 characters")
        String name,

        @NotBlank(message = "Integration protocol is required")
        @Size(max = 50, message = "Protocol must not exceed 50 characters")
        String integrationProtocol,

        Boolean enabled

) {
}
