package com.example.paylink.BillerCatalog.dto;

public record BillerResponse(
        String billerId,
        String name,
        String integrationProtocol,
        Boolean enabled
){

};
