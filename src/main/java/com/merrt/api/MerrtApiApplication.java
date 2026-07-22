package com.merrt.api;

import com.merrt.api.config.MerrtMockProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Entry point for the merrt.com.tr Telco API Sandbox — a TMF-compliant
 * playground covering PCM, CPQ, Payment, Customer, Inventory, Agreement
 * and Service domains. The engine serves responses from static JSON
 * resources and is tuned for GraalVM Native Image deployment.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableConfigurationProperties(MerrtMockProperties.class)
public class MerrtApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(MerrtApiApplication.class, args);
    }
}
