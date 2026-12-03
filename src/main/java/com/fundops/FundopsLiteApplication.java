package com.fundops;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FundopsLiteApplication {

    public static void main(String[] args) {
        SpringApplication.run(FundopsLiteApplication.class, args);
    }

}
