package com.smartvault;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class SmartVaultApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartVaultApplication.class, args);
    }
}
