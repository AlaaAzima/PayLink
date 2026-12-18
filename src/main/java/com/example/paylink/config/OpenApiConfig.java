package com.example.paylink.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI payLinkOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("PayLink Digital Wallet & Bill Payment API")
                        .version("2.0")
                        .description("REST API for PayLink customer/agent wallets, biller catalog, "
                                + "bill inquiry and payment processing, biller callbacks, "
                                + "notifications, support operations, admin configuration/reports, "
                                + "and immutable audit logs."));
    }
}
