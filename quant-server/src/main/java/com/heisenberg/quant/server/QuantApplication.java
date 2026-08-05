package com.heisenberg.quant.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "com.heisenberg.quant")
@EnableScheduling
public class QuantApplication {
    public static void main(String[] args) {
        SpringApplication.run(QuantApplication.class, args);
    }
}
