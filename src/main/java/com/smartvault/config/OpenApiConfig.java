package com.smartvault.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI smartVaultOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("SmartVault REST API")
                        .version("1.0.0")
                        .description("SmartVault – Secure Document Management & Access Control Platform API. "
                                + "Protected endpoints require an authenticated session and CSRF token for state-changing requests.")
                        .contact(new Contact().name("SmartVault Engineering"))
                        .license(new License().name("MIT / Internship Project")));
    }
}
