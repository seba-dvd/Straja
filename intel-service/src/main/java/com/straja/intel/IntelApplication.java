package com.straja.intel;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class IntelApplication {

    public static void main(String[] args) {
        SpringApplication.run(IntelApplication.class, args);
    }
}
