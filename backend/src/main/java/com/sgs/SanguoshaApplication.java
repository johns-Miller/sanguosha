package com.sgs;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SanguoshaApplication {
    public static void main(String[] args) {
        SpringApplication.run(SanguoshaApplication.class, args);
    }
}