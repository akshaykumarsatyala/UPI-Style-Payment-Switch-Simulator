package com.akshay.upiswitch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class UpiSwitchApplication {
    public static void main(String[] args) {
        SpringApplication.run(UpiSwitchApplication.class, args);
    }
}
