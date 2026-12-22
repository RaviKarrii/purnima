package com.example.purnima;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class PurnimaApplication {

    public static void main(String[] args) {
        SpringApplication.run(PurnimaApplication.class, args);
    }

}
