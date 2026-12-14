package com.momcravings.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@ConfigurationPropertiesScan
// Order confirmation emails are sent in the background (OrderNotifier); with virtual threads enabled,
// Spring Boot runs @Async work on virtual threads.
@EnableAsync
public class MomCravingsApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(MomCravingsApiApplication.class, args);
    }
}
